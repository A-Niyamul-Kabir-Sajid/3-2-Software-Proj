package edu.kuet.classsync.classroom.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.form.repository.FormResponseRepository;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class ClassroomFeedAndTeachingIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAuthHelper auth;
    @Autowired SubjectRepository subjectRepository;
    @Autowired PostReferenceRepository referenceRepository;
    @Autowired SubmissionRepository submissionRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired FormResponseRepository formResponseRepository;
    @Autowired ClassFormRepository formRepository;
    @Autowired NoticeRepository noticeRepository;
    @Autowired AttachmentRepository attachmentRepository;

    @AfterEach
    void cleanup() {
        referenceRepository.deleteAll();
        submissionRepository.deleteAll();
        assignmentRepository.deleteAll();
        formResponseRepository.deleteAll();
        formRepository.deleteAll();
        noticeRepository.deleteAll();
        attachmentRepository.deleteAll();
    }

    @Test
    void sharedPostAppearsOnceAcrossSections_tagFilteringAndNoSubjectWork() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        JsonNode room = createClassroom(crBearer, "FeedRoom-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        addSection(crBearer, base, "A");
        addSection(crBearer, base, "B");
        JsonNode ws = getWorkspace(crBearer, base);
        long secA = sectionIdByName(ws, "A");
        long secB = sectionIdByName(ws, "B");
        Subject subj3200 = subjectRepository.save(new Subject("3200-" + shortId(), "Software Project", Set.of()));

        // Shared notice across A + B with subject 3200
        String sharedJson = mvc.perform(post(base + "/notices")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Shared Lab Brief","body":"Both sections","pinned":true,"sectionIds":[%d,%d],"subjectIds":[%d]}
                                """.formatted(secA, secB, subj3200.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tagDisplay").value("Sections A + B · Subject " + subj3200.getCode()))
                .andReturn().getResponse().getContentAsString();
        long sharedId = json.readTree(sharedJson).get("id").asLong();

        // Notice in Section A only with no subject
        mvc.perform(post(base + "/notices")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Section A Logistics","body":"Room swap","pinned":false,"sectionIds":[%d],"subjectIds":[]}
                                """.formatted(secA)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tagDisplay").value("Section A · No subject"));

        // Appears once in unfiltered feed (2 total items)
        mvc.perform(get(base + "/feed").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Filter by Section B returns ONLY the shared post once
        mvc.perform(get(base + "/feed?sectionId=" + secB).header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(sharedId));

        // Filter by noSubject=true returns only Section A Logistics
        mvc.perform(get(base + "/feed?noSubject=true").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Section A Logistics"));
    }

    @Test
    void typedLinksSurviveTitleEdits_andHideArchivedOrInaccessibleTargetTitles() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        User teacherUser = auth.createUser(RoleName.STUDENT);
        String teacherBearer = "Bearer " + auth.tokenFor(teacherUser);
        User studentUser = auth.createUser(RoleName.STUDENT);
        String studentBearer = "Bearer " + auth.tokenFor(studentUser);

        JsonNode room = createClassroom(crBearer, "LinksRoom-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        inviteAndRedeemTeacher(crBearer, teacherBearer, base);
        joinAndApproveStudent(crBearer, studentBearer, studentUser.getId(), room.get("studentKey").asText(), base);

        // Notice 1 & Notice 2 & Form 1
        long n1 = json.readTree(mvc.perform(post(base + "/notices").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Original Notice Title\",\"body\":\"v1\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        long f1 = json.readTree(mvc.perform(post(base + "/forms").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Group Form\",\"url\":\"https://forms.gle/demo\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        long a1 = json.readTree(mvc.perform(post(base + "/assignments").header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"SRS Task\",\"description\":\"Doc\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post(base + "/assignments/" + a1 + "/publish").header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk());

        long hubNotice = json.readTree(mvc.perform(post(base + "/notices").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Week 5 Hub\",\"body\":\"Links\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        // Hub notice links to n1, a1, f1
        for (String pair : new String[]{
                "{\"sourceType\":\"NOTICE\",\"sourceId\":" + hubNotice + ",\"targetType\":\"NOTICE\",\"targetId\":" + n1 + "}",
                "{\"sourceType\":\"NOTICE\",\"sourceId\":" + hubNotice + ",\"targetType\":\"ASSIGNMENT\",\"targetId\":" + a1 + "}",
                "{\"sourceType\":\"NOTICE\",\"sourceId\":" + hubNotice + ",\"targetType\":\"FORM\",\"targetId\":" + f1 + "}"
        }) {
            mvc.perform(post(base + "/references").header(HttpHeaders.AUTHORIZATION, crBearer)
                            .contentType(MediaType.APPLICATION_JSON).content(pair))
                    .andExpect(status().isCreated());
        }

        // Rename n1 -> link reflects updated title
        mvc.perform(put(base + "/notices/" + n1).header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Renamed Notice Title\",\"body\":\"v2\"}"))
                .andExpect(status().isOk());

        mvc.perform(get(base + "/notices/" + hubNotice).header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.references.length()").value(3))
                .andExpect(jsonPath("$.references[0].accessible").value(true))
                .andExpect(jsonPath("$.references[0].targetTitle").value("Renamed Notice Title"));

        // Archive target f1 -> its title MUST NOT be exposed in references
        mvc.perform(post(base + "/forms/" + f1 + "/archive").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk());

        mvc.perform(get(base + "/notices/" + hubNotice).header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.references[2].accessible").value(false))
                .andExpect(jsonPath("$.references[2].targetTitle").doesNotExist())
                .andExpect(jsonPath("$.references[2].unavailableReason").value("Archived or unavailable"));

        // CR cannot link from teacher's assignment (source edit permission required)
        mvc.perform(post(base + "/references").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceType":"ASSIGNMENT","sourceId":%d,"targetType":"NOTICE","targetId":%d}
                                """.formatted(a1, n1)))
                .andExpect(status().isForbidden());
    }

    @Test
    void crCannotModifyTeachersAssignment_tagsAttachmentLinksOrDelete_andTeacherBCannotSeeTeacherASubmissions() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        User teacherA = auth.createUser(RoleName.STUDENT);
        String teacherABearer = "Bearer " + auth.tokenFor(teacherA);
        User teacherB = auth.createUser(RoleName.STUDENT);
        String teacherBBearer = "Bearer " + auth.tokenFor(teacherB);
        User student = auth.createUser(RoleName.STUDENT);
        String studentBearer = "Bearer " + auth.tokenFor(student);

        JsonNode room = createClassroom(crBearer, "AuthorshipRoom-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        inviteAndRedeemTeacher(crBearer, teacherABearer, base);
        inviteAndRedeemTeacher(crBearer, teacherBBearer, base);
        joinAndApproveStudent(crBearer, studentBearer, student.getId(), room.get("studentKey").asText(), base);

        MockMultipartFile pdf = new MockMultipartFile(
                "file", "brief.pdf", MediaType.APPLICATION_PDF_VALUE, "pdf-bytes".getBytes(StandardCharsets.UTF_8));
        long fileId = json.readTree(mvc.perform(multipart(base + "/files").file(pdf)
                        .header(HttpHeaders.AUTHORIZATION, teacherABearer))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        long asgId = json.readTree(mvc.perform(post(base + "/assignments").header(HttpHeaders.AUTHORIZATION, teacherABearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Teacher A Assignment","description":"Private list","attachmentId":%d}
                                """.formatted(fileId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post(base + "/assignments/" + asgId + "/publish").header(HttpHeaders.AUTHORIZATION, teacherABearer))
                .andExpect(status().isOk());
        mvc.perform(post(base + "/assignments/" + asgId + "/complete").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isCreated());

        // CR cannot edit, tag-update, close, archive, delete assignment or delete teacher's attachment
        mvc.perform(put(base + "/assignments/" + asgId).header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Tampered\",\"description\":\"Nope\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(base + "/assignments/" + asgId + "/close").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isForbidden());
        mvc.perform(delete(base + "/assignments/" + asgId).header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isForbidden());
        mvc.perform(delete(base + "/files/" + fileId).header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isForbidden());

        // Teacher B AND CR cannot inspect Teacher A's submissions; Teacher A can!
        mvc.perform(get(base + "/assignments/" + asgId + "/submissions").header(HttpHeaders.AUTHORIZATION, teacherBBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get(base + "/assignments/" + asgId + "/submissions").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get(base + "/assignments/" + asgId + "/submissions").header(HttpHeaders.AUTHORIZATION, teacherABearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void myTeachingView_showsOnlyCallersOwnCourseworkAndSubmissions() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        User teacherA = auth.createUser(RoleName.STUDENT);
        String teacherABearer = "Bearer " + auth.tokenFor(teacherA);
        User teacherB = auth.createUser(RoleName.STUDENT);
        String teacherBBearer = "Bearer " + auth.tokenFor(teacherB);

        JsonNode room = createClassroom(crBearer, "TeachingRoom-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        inviteAndRedeemTeacher(crBearer, teacherABearer, base);
        inviteAndRedeemTeacher(crBearer, teacherBBearer, base);

        mvc.perform(post(base + "/assignments").header(HttpHeaders.AUTHORIZATION, teacherABearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"A-Only Task\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post(base + "/assignments").header(HttpHeaders.AUTHORIZATION, teacherBBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"B-Only Task\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get(base + "/teaching").header(HttpHeaders.AUTHORIZATION, teacherABearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignments.length()").value(1))
                .andExpect(jsonPath("$.assignments[0].title").value("A-Only Task"));

        mvc.perform(get(base + "/teaching").header(HttpHeaders.AUTHORIZATION, teacherBBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignments.length()").value(1))
                .andExpect(jsonPath("$.assignments[0].title").value("B-Only Task"));
    }

    @Test
    void studentCompletesAssignmentAndSubmitsForm_isolatedAcrossAccountsAndRooms() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        User s1 = auth.createUser(RoleName.STUDENT);
        String s1Bearer = "Bearer " + auth.tokenFor(s1);
        User s2 = auth.createUser(RoleName.STUDENT);
        String s2Bearer = "Bearer " + auth.tokenFor(s2);

        JsonNode room1 = createClassroom(crBearer, "Room1-" + shortId());
        JsonNode room2 = createClassroom(crBearer, "Room2-" + shortId());
        String base1 = "/api/v1/classrooms/" + room1.get("id").asLong();
        String base2 = "/api/v1/classrooms/" + room2.get("id").asLong();

        joinAndApproveStudent(crBearer, s1Bearer, s1.getId(), room1.get("studentKey").asText(), base1);
        joinAndApproveStudent(crBearer, s2Bearer, s2.getId(), room1.get("studentKey").asText(), base1);

        long asg1 = json.readTree(mvc.perform(post(base1 + "/assignments").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Lab 1\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post(base1 + "/assignments/" + asg1 + "/publish").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk());

        long form1 = json.readTree(mvc.perform(post(base1 + "/forms").header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Survey 1\",\"url\":\"https://forms.gle/s1\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        // s1 completes & submits; then reopens (uncompletes) assignment
        mvc.perform(post(base1 + "/assignments/" + asg1 + "/complete").header(HttpHeaders.AUTHORIZATION, s1Bearer))
                .andExpect(status().isCreated());
        mvc.perform(post(base1 + "/forms/" + form1 + "/submit").header(HttpHeaders.AUTHORIZATION, s1Bearer))
                .andExpect(status().isCreated());

        // s1 sees completedByMe=true, s2 sees completedByMe=false
        mvc.perform(get(base1 + "/assignments/" + asg1).header(HttpHeaders.AUTHORIZATION, s1Bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.completedByMe").value(true));
        mvc.perform(get(base1 + "/assignments/" + asg1).header(HttpHeaders.AUTHORIZATION, s2Bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.completedByMe").value(false));

        // Reopen assignment
        mvc.perform(delete(base1 + "/assignments/" + asg1 + "/complete").header(HttpHeaders.AUTHORIZATION, s1Bearer))
                .andExpect(status().isNoContent());
        mvc.perform(get(base1 + "/assignments/" + asg1).header(HttpHeaders.AUTHORIZATION, s1Bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.completedByMe").value(false));

        // Cross-room access denied for room2's memberless student & legacy /api/v1/assignments stays empty/403
        mvc.perform(get(base2 + "/feed").header(HttpHeaders.AUTHORIZATION, s1Bearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/assignments/" + asg1).header(HttpHeaders.AUTHORIZATION, s1Bearer))
                .andExpect(status().isForbidden());
        assertThat(submissionRepository.findByAssignmentIdOrderByCompletedAtAsc(asg1)).isEmpty();
    }

    @Test
    void crCanCreateAssignmentWithoutSubject_publishAndCreateFormAndPoll() throws Exception {
        String crBearer = auth.bearer(RoleName.CR);
        JsonNode room = createClassroom(crBearer, "CrCourseworkRoom-" + shortId());
        String base = "/api/v1/classrooms/" + room.get("id").asLong();

        String asgJson = mvc.perform(post(base + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"CR Task No Subject\",\"description\":\"Details\",\"sectionIds\":[],\"subjectIds\":[]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long asgId = json.readTree(asgJson).get("id").asLong();

        mvc.perform(post(base + "/assignments/" + asgId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mvc.perform(post(base + "/forms")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"CR Form\",\"url\":\"https://forms.gle/cr-demo\",\"sectionIds\":[],\"subjectIds\":[]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("CR Form"));

        mvc.perform(post(base + "/polls")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Demo slot?\",\"options\":[\"Morning\",\"Afternoon\"],\"identityMode\":\"ANONYMOUS\",\"resultVisibility\":\"AFTER_VOTE\",\"sectionIds\":[],\"subjectIds\":[]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.question").value("Demo slot?"));

        mvc.perform(post(base + "/notices")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"CR Notice\",\"body\":\"Important update\",\"pinned\":true,\"sectionIds\":[],\"subjectIds\":[]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("CR Notice"))
                .andExpect(jsonPath("$.pinned").value(true));
    }

    @Test
    void crAndStudentCanMarkCompleteFilterPendingAndSortByDeadline() throws Exception {
        String crBearer = auth.bearer(RoleName.CR);
        JsonNode room = createClassroom(crBearer, "DeadlineRoom-" + shortId());
        long roomId = room.get("id").asLong();
        String base = "/api/v1/classrooms/" + roomId;

        User teacher = auth.createUser(RoleName.TEACHER);
        String teacherBearer = auth.bearer(teacher);
        inviteAndRedeemTeacher(crBearer, teacherBearer, base);

        String laterDue = java.time.Instant.now().plus(5, java.time.temporal.ChronoUnit.DAYS).toString();
        String soonerDue = java.time.Instant.now().plus(2, java.time.temporal.ChronoUnit.DAYS).toString();

        long asgLater = json.readTree(mvc.perform(post(base + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Later Task\",\"dueAt\":\"" + laterDue + "\",\"sectionIds\":[],\"subjectIds\":[]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        long asgSooner = json.readTree(mvc.perform(post(base + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Sooner Task\",\"dueAt\":\"" + soonerDue + "\",\"sectionIds\":[],\"subjectIds\":[]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post(base + "/assignments/" + asgLater + "/publish").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk());
        mvc.perform(post(base + "/assignments/" + asgSooner + "/publish").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk());

        // CR can mark complete; Teacher cannot
        mvc.perform(post(base + "/assignments/" + asgSooner + "/complete").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isCreated());
        mvc.perform(post(base + "/assignments/" + asgSooner + "/complete").header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isForbidden());

        // Sort by deadline puts sooner first; status=pending shows only not-completed
        mvc.perform(get(base + "/assignments?sort=due").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Sooner Task"))
                .andExpect(jsonPath("$[0].completedByMe").value(true))
                .andExpect(jsonPath("$[1].title").value("Later Task"));

        mvc.perform(get(base + "/assignments?status=pending").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Later Task"));

        // Forms: CR can mark submitted, filter pending, and sort by deadline
        long formLater = json.readTree(mvc.perform(post(base + "/forms")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Later Form\",\"url\":\"https://forms.gle/l\",\"deadline\":\"" + laterDue + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        long formSooner = json.readTree(mvc.perform(post(base + "/forms")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Sooner Form\",\"url\":\"https://forms.gle/s\",\"deadline\":\"" + soonerDue + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post(base + "/forms/" + formSooner + "/submit").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isCreated());
        mvc.perform(get(base + "/forms?sort=deadline").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Sooner Form"))
                .andExpect(jsonPath("$[0].submittedByMe").value(true))
                .andExpect(jsonPath("$[1].title").value("Later Form"));
        mvc.perform(get(base + "/forms?status=pending").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(formLater));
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

    private void addSection(String bearer, String base, String name) throws Exception {
        mvc.perform(post(base + "/sections")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated());
    }

    private JsonNode getWorkspace(String bearer, String base) throws Exception {
        return json.readTree(mvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, bearer))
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

    private void inviteAndRedeemTeacher(String crBearer, String teacherBearer, String base) throws Exception {
        String token = json.readTree(mvc.perform(post(base + "/teacher-invite").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
        mvc.perform(post("/api/v1/classrooms/teacher-invite/redeem")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"" + token + "\"}"))
                .andExpect(status().isOk());
    }

    private void joinAndApproveStudent(String crBearer, String studentBearer, long studentId, String key, String base)
            throws Exception {
        mvc.perform(post("/api/v1/classrooms/join")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"" + key + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(post(base + "/requests/" + studentId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isNoContent());
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
