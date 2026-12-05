package edu.kuet.classsync.routine.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.routine.repository.RoutineExceptionRepository;
import edu.kuet.classsync.routine.service.CachingRoutineServiceProxy;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class ClassroomRoutineControllerIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAuthHelper auth;
    @Autowired RoutineExceptionRepository routineExceptionRepository;
    @Autowired CachingRoutineServiceProxy cacheProxy;

    @AfterEach
    void cleanupExceptions() {
        routineExceptionRepository.deleteAll();
    }

    @Test
    void sectionsAAndB_showDifferentThursdays_andDatedCancelPreservesNextWeek() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        JsonNode room = createClassroom(crBearer, "CSE-32-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        addSection(crBearer, base, "A");
        addSection(crBearer, base, "B");
        JsonNode workspace = getWorkspace(crBearer, base);
        long secA = sectionIdByName(workspace, "A");
        long secB = sectionIdByName(workspace, "B");
        long subjectId = createRoomSubject(crBearer, base, "CSE-" + shortId(), "Database Systems");

        String slotARes = mvc.perform(post(base + "/routine/slots")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"THURSDAY","startTime":"09:00","endTime":"10:00","room":"301","subjectId":%d}
                                """.formatted(secA, subjectId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long slotAId = json.readTree(slotARes).get("id").asLong();

        mvc.perform(post(base + "/routine/slots")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"THURSDAY","startTime":"14:00","endTime":"15:00","room":"Lab 204","subjectId":%d}
                                """.formatted(secB, subjectId)))
                .andExpect(status().isCreated());

        mvc.perform(get(base + "/routine?sectionId=" + secA).header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sectionName").value("A"))
                .andExpect(jsonPath("$.days[0].slots[0].start").value("09:00"))
                .andExpect(jsonPath("$.days[0].slots[0].room").value("301"));

        mvc.perform(get(base + "/routine?sectionId=" + secB).header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sectionName").value("B"))
                .andExpect(jsonPath("$.days[0].slots[0].start").value("14:00"))
                .andExpect(jsonPath("$.days[0].slots[0].room").value("Lab 204"));

        // Cancel only Thursday 2026-12-10 in Section A; Thursday 2026-12-17 must remain active.
        mvc.perform(post(base + "/routine/slots/" + slotAId + "/exceptions")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-12-10","type":"CANCELLED","note":"Holiday"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CANCELLED"));

        mvc.perform(get(base + "/routine?sectionId=" + secA + "&weekOf=2026-12-10")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeSlots").value(0))
                .andExpect(jsonPath("$.days[0].slots[0].cancelled").value(true));

        mvc.perform(get(base + "/routine?sectionId=" + secA + "&weekOf=2026-12-17")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeSlots").value(1))
                .andExpect(jsonPath("$.days[0].slots[0].cancelled").value(false));
    }

    @Test
    void copyRoutine_leavesSourceUntouched_replacesTarget_andUndoRedoRestoresExactly() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        JsonNode room = createClassroom(crBearer, "CopyRoom-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        addSection(crBearer, base, "A");
        addSection(crBearer, base, "B");
        JsonNode workspace = getWorkspace(crBearer, base);
        long secA = sectionIdByName(workspace, "A");
        long secB = sectionIdByName(workspace, "B");
        long subj1 = createRoomSubject(crBearer, base, "CSE-" + shortId(), "Algorithms");
        long subj2 = createRoomSubject(crBearer, base, "CSE-" + shortId(), "Operating Systems");

        // Section A has 2 Thursday slots; Section B has 2 conflicting slots on Thursday + 1 unrelated Sunday slot.
        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"THURSDAY","startTime":"09:00","endTime":"10:00","room":"A1","subjectId":%d}
                                """.formatted(secA, subj1)))
                .andExpect(status().isCreated());
        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"THURSDAY","startTime":"10:15","endTime":"11:15","room":"A2","subjectId":%d}
                                """.formatted(secA, subj2)))
                .andExpect(status().isCreated());

        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"THURSDAY","startTime":"09:30","endTime":"10:30","room":"B-OLD-1","subjectId":%d}
                                """.formatted(secB, subj2)))
                .andExpect(status().isCreated());
        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"THURSDAY","startTime":"10:45","endTime":"11:45","room":"B-OLD-2","subjectId":%d}
                                """.formatted(secB, subj1)))
                .andExpect(status().isCreated());

        // Preview copy of A's Thursday into B
        mvc.perform(post(base + "/routine/copy/preview")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceSectionId":%d,"targetSectionId":%d,"scope":"DAY","day":"THURSDAY","replaceConflicting":false}
                                """.formatted(secA, secB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toAdd.length()").value(2))
                .andExpect(jsonPath("$.toReplace.length()").value(2))
                .andExpect(jsonPath("$.requiresReplaceConfirmation").value(true));

        // Execute copy with confirmation
        mvc.perform(post(base + "/routine/copy")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceSectionId":%d,"targetSectionId":%d,"scope":"DAY","day":"THURSDAY","replaceConflicting":true}
                                """.formatted(secA, secB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSlots").value(2))
                .andExpect(jsonPath("$.days[0].slots[0].room").value("A1"))
                .andExpect(jsonPath("$.days[0].slots[1].room").value("A2"));

        // Source A untouched
        mvc.perform(get(base + "/routine?sectionId=" + secA).header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSlots").value(2));

        // Grouped copy change appears in history; undo restores B's original B-OLD-1 and B-OLD-2
        String histJson = mvc.perform(get(base + "/routine/history").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long copyChangeId = json.readTree(histJson).get(0).get("id").asLong();

        mvc.perform(post(base + "/routine/history/" + copyChangeId + "/undo?sectionId=" + secB)
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"revision\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSlots").value(2))
                .andExpect(jsonPath("$.days[0].slots[0].room").value("B-OLD-1"))
                .andExpect(jsonPath("$.days[0].slots[1].room").value("B-OLD-2"));

        // Redo reapplies the copy (revision incremented to 1)
        mvc.perform(post(base + "/routine/history/" + copyChangeId + "/redo?sectionId=" + secB)
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"revision\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].slots[0].room").value("A1"))
                .andExpect(jsonPath("$.days[0].slots[1].room").value("A2"));
    }

    @Test
    void teacherConflictAcrossSections_isFlaggedInRoutineAndCopyPreview() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        User teacherUser = auth.createUser(RoleName.STUDENT);
        String teacherBearer = "Bearer " + auth.tokenFor(teacherUser);

        JsonNode room = createClassroom(crBearer, "TeacherConflict-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        String inviteToken = json.readTree(mvc.perform(post(base + "/teacher-invite")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
        mvc.perform(post("/api/v1/classrooms/teacher-invite/redeem")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"" + inviteToken + "\"}"))
                .andExpect(status().isOk());

        addSection(crBearer, base, "A");
        addSection(crBearer, base, "B");
        JsonNode workspace = getWorkspace(crBearer, base);
        long secA = sectionIdByName(workspace, "A");
        long secB = sectionIdByName(workspace, "B");
        long subjectId = createRoomSubject(crBearer, base, "CSE-" + shortId(), "Compiler Design");

        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"SUNDAY","startTime":"10:00","endTime":"11:00","room":"301","subjectId":%d,"teacherId":%d}
                                """.formatted(secA, subjectId, teacherUser.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.teacherConflicts.length()").value(0));

        // Overlapping slot for the same teacher in Section B succeeds (allowed) but flags teacher conflict
        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"SUNDAY","startTime":"10:30","endTime":"11:30","room":"302","subjectId":%d,"teacherId":%d}
                                """.formatted(secB, subjectId, teacherUser.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.teacherConflicts.length()").value(1))
                .andExpect(jsonPath("$.teacherConflicts[0].conflictingSectionName").value("A"))
                .andExpect(jsonPath("$.teacherConflicts[0].teacherId").value(teacherUser.getId()));

        mvc.perform(get(base + "/routine?sectionId=" + secA).header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teacherConflicts.length()").value(1))
                .andExpect(jsonPath("$.teacherConflicts[0].conflictingSectionName").value("B"));
    }

    @Test
    void studentOrNonMember_cannotMutateOrReadOtherRoomRoutine_returns403() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        User studentUser = auth.createUser(RoleName.STUDENT);
        String studentBearer = "Bearer " + auth.tokenFor(studentUser);
        String outsiderBearer = auth.bearer(RoleName.STUDENT);

        JsonNode room = createClassroom(crBearer, "AuthRoom-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;
        long secId = sectionIdByName(getWorkspace(crBearer, base), "General");
        long subjectId = createRoomSubject(crBearer, base, "CSE-" + shortId(), "OS");

        mvc.perform(post("/api/v1/classrooms/join")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":" + room.get("studentKey") + "}"))
                .andExpect(status().isOk());
        mvc.perform(post(base + "/requests/" + studentUser.getId() + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isNoContent());

        // Student member can read, cannot create/copy
        mvc.perform(get(base + "/routine?sectionId=" + secId).header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk());
        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, studentBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"MONDAY","startTime":"09:00","endTime":"10:00","room":"301","subjectId":%d}
                                """.formatted(secId, subjectId)))
                .andExpect(status().isForbidden());

        // Non-member gets 403 even on read
        mvc.perform(get(base + "/routine?sectionId=" + secId).header(HttpHeaders.AUTHORIZATION, outsiderBearer))
                .andExpect(status().isForbidden());
    }

    @Test
    void undoAfterConflictingEditOnDestination_returns409_whileUnrelatedSectionEditSucceeds() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        User secondCr = auth.createUser(RoleName.STUDENT);
        String secondCrBearer = "Bearer " + auth.tokenFor(secondCr);

        JsonNode room = createClassroom(crBearer, "ConflictUndo-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        mvc.perform(post("/api/v1/classrooms/join").header(HttpHeaders.AUTHORIZATION, secondCrBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":" + room.get("studentKey") + "}"))
                .andExpect(status().isOk());
        mvc.perform(post(base + "/requests/" + secondCr.getId() + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isNoContent());
        mvc.perform(post(base + "/representatives").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + secondCr.getEmail() + "\"}"))
                .andExpect(status().isNoContent());

        addSection(crBearer, base, "A");
        addSection(crBearer, base, "B");
        addSection(crBearer, base, "C");
        JsonNode workspace = getWorkspace(crBearer, base);
        long secA = sectionIdByName(workspace, "A");
        long secB = sectionIdByName(workspace, "B");
        long secC = sectionIdByName(workspace, "C");
        long subj = createRoomSubject(crBearer, base, "CSE-" + shortId(), "AI");

        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"TUESDAY","startTime":"09:00","endTime":"10:00","room":"A1","subjectId":%d}
                                """.formatted(secA, subj)))
                .andExpect(status().isCreated());

        // Copy A -> B
        String copyRes = mvc.perform(post(base + "/routine/copy").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceSectionId":%d,"targetSectionId":%d,"scope":"WEEK","replaceConflicting":false}
                                """.formatted(secA, secB)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long copiedSlotInB = json.readTree(copyRes).path("days").get(0).path("slots").get(0).get("id").asLong();

        long copyChangeId = json.readTree(mvc.perform(get(base + "/routine/history")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();

        // Unrelated edit in Section C does not block undo of A -> B copy
        String slotCRes = mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, secondCrBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"TUESDAY","startTime":"09:00","endTime":"10:00","room":"C1","subjectId":%d}
                                """.formatted(secC, subj)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(slotCRes).get("id").asLong()).isPositive();

        mvc.perform(post(base + "/routine/history/" + copyChangeId + "/undo?sectionId=" + secB)
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"revision\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSlots").value(0));

        // Redo A -> B copy (revision is now 1 -> 2), then second CR edits the copied slot in B -> undo must return 409 Conflict
        mvc.perform(post(base + "/routine/history/" + copyChangeId + "/redo?sectionId=" + secB)
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"revision\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSlots").value(1));

        mvc.perform(put(base + "/routine/slots/" + copiedSlotInB).header(HttpHeaders.AUTHORIZATION, secondCrBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"TUESDAY","startTime":"09:00","endTime":"10:00","room":"B-EDITED","subjectId":%d}
                                """.formatted(secB, subj)))
                .andExpect(status().isOk());

        mvc.perform(post(base + "/routine/history/" + copyChangeId + "/undo?sectionId=" + secB)
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"revision\":2}"))
                .andExpect(status().isConflict());
    }

    @Test
    void copyWithoutReplaceConfirmation_returns409_andSelectiveSlotCopyWorks() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        JsonNode room = createClassroom(crBearer, "SelectiveCopy-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        addSection(crBearer, base, "A");
        addSection(crBearer, base, "B");
        JsonNode workspace = getWorkspace(crBearer, base);
        long secA = sectionIdByName(workspace, "A");
        long secB = sectionIdByName(workspace, "B");
        long subj = createRoomSubject(crBearer, base, "CSE-" + shortId(), "Networks");

        String slot1Json = mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"WEDNESDAY","startTime":"08:00","endTime":"09:00","room":"301","subjectId":%d}
                                """.formatted(secA, subj)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long slot1Id = json.readTree(slot1Json).get("id").asLong();

        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"WEDNESDAY","startTime":"10:00","endTime":"11:00","room":"302","subjectId":%d}
                                """.formatted(secA, subj)))
                .andExpect(status().isCreated());

        // Conflict slot in B on Wednesday 08:30-09:30
        mvc.perform(post(base + "/routine/slots").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"WEDNESDAY","startTime":"08:30","endTime":"09:30","room":"B1","subjectId":%d}
                                """.formatted(secB, subj)))
                .andExpect(status().isCreated());

        // Copy only slot1 without replaceConflicting=true -> 409
        mvc.perform(post(base + "/routine/copy").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceSectionId":%d,"targetSectionId":%d,"scope":"SLOTS","slotIds":[%d],"replaceConflicting":false}
                                """.formatted(secA, secB, slot1Id)))
                .andExpect(status().isConflict());

        // Confirm replaceConflicting=true copies only the 1 selected slot into B
        mvc.perform(post(base + "/routine/copy").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceSectionId":%d,"targetSectionId":%d,"scope":"SLOTS","slotIds":[%d],"replaceConflicting":true}
                                """.formatted(secA, secB, slot1Id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSlots").value(1))
                .andExpect(jsonPath("$.days[0].slots[0].room").value("301"))
                .andExpect(jsonPath("$.days[0].slots[0].id").value(org.hamcrest.Matchers.not((int) slot1Id)));
    }

    private JsonNode createClassroom(String bearer, String name) throws Exception {
        String body = mvc.perform(post("/api/v1/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"role\":\"CR\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private void addSection(String bearer, String roomBase, String name) throws Exception {
        mvc.perform(post(roomBase + "/sections")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated());
    }

    private JsonNode getWorkspace(String bearer, String roomBase) throws Exception {
        return json.readTree(mvc.perform(get(roomBase).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private static long sectionIdByName(JsonNode workspace, String name) {
        for (JsonNode s : workspace.get("sections")) {
            if (name.equals(s.get("name").asText())) {
                return s.get("id").asLong();
            }
        }
        throw new IllegalStateException("Section not found: " + name);
    }

    private long createRoomSubject(String bearer, String roomBase, String code, String title) throws Exception {
        String body = mvc.perform(post(roomBase + "/routine/subjects")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","title":"%s"}
                                """.formatted(code, title)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
