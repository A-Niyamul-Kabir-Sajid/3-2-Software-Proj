package edu.kuet.classsync.chat.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationRepository;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.routine.repository.RoutineExceptionRepository;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.DayOfWeek;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class ClassroomChatAndNotificationsIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAuthHelper auth;
    @Autowired ChatMessageRepository chatRepository;
    @Autowired ClassroomNotificationRepository notificationRepository;
    @Autowired CommentRepository commentRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired ClassFormRepository formRepository;
    @Autowired NoticeRepository noticeRepository;
    @Autowired RoutineExceptionRepository exceptionRepository;
    @Autowired RoutineSlotRepository slotRepository;

    @AfterEach
    void cleanup() {
        chatRepository.deleteAll();
        notificationRepository.deleteAll();
        assignmentRepository.findAll().forEach(a -> commentRepository.clearParentsByAssignmentId(a.getId()));
        commentRepository.deleteAll();
        exceptionRepository.deleteAll();
        slotRepository.deleteAll();
        assignmentRepository.deleteAll();
        formRepository.deleteAll();
        noticeRepository.deleteAll();
    }

    @Test
    void crossSectionChat_crossRoomIsolation_reconnectCatchUpAndDeduplication() throws Exception {
        RoomMembers r1 = createRoomWithMembers("Room1");
        RoomMembers r2 = createRoomWithMembers("Room2");

        // Add Section B in Room 1; Ana selects General (Section A), Ben selects Section B
        long secBId = addSection(r1.roomId(), r1.crBearer(), "Section B");
        mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/sections/" + secBId + "/select")
                        .header(HttpHeaders.AUTHORIZATION, r1.benBearer()))
                .andExpect(status().isOk());

        // Ana (Section A) and Ben (Section B) share Room 1 chat
        String msg1Json = mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/chat/messages")
                        .header(HttpHeaders.AUTHORIZATION, r1.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"Hello from Section A","clientMessageId":"dup-key-1"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classroomId").value(r1.roomId()))
                .andReturn().getResponse().getContentAsString();
        long msg1Id = json.readTree(msg1Json).get("id").asLong();

        // Retry with same clientMessageId deduplicates cleanly
        mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/chat/messages")
                        .header(HttpHeaders.AUTHORIZATION, r1.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"Hello from Section A","clientMessageId":"dup-key-1"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(msg1Id));

        String msg2Json = mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/chat/messages")
                        .header(HttpHeaders.AUTHORIZATION, r1.benBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"Hi back from Section B"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long msg2Id = json.readTree(msg2Json).get("id").asLong();

        // Both sections see all Room 1 messages
        mvc.perform(get("/api/v1/classrooms/" + r1.roomId() + "/chat/messages")
                        .header(HttpHeaders.AUTHORIZATION, r1.benBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].content").value(hasItem("Hello from Section A")))
                .andExpect(jsonPath("$[*].content").value(hasItem("Hi back from Section B")));

        // Reconnect catch-up with afterId returns only newer missed messages in chronological order
        mvc.perform(get("/api/v1/classrooms/" + r1.roomId() + "/chat/messages?afterId=" + msg1Id)
                        .header(HttpHeaders.AUTHORIZATION, r1.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(msg2Id))
                .andExpect(jsonPath("$[0].content").value("Hi back from Section B"));

        // Room 2 outsider is denied on Room 1 chat & online; Room 2 history contains zero Room 1 messages
        mvc.perform(get("/api/v1/classrooms/" + r1.roomId() + "/chat/messages")
                        .header(HttpHeaders.AUTHORIZATION, r2.anaBearer()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/chat/messages")
                        .header(HttpHeaders.AUTHORIZATION, r2.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"Cross room leak"}"""))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms/" + r2.roomId() + "/chat/messages")
                        .header(HttpHeaders.AUTHORIZATION, r2.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Author or CR can delete; another student gets 403
        mvc.perform(delete("/api/v1/classrooms/" + r1.roomId() + "/chat/messages/" + msg1Id)
                        .header(HttpHeaders.AUTHORIZATION, r1.benBearer()))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/classrooms/" + r1.roomId() + "/chat/messages/" + msg1Id)
                        .header(HttpHeaders.AUTHORIZATION, r1.crBearer()))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/classrooms/" + r1.roomId() + "/chat/messages")
                        .header(HttpHeaders.AUTHORIZATION, r1.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void businessChangesPersistNotifications_reconnectCatchUpAndPrivateThreadFiltering() throws Exception {
        RoomMembers r = createRoomWithMembers("NotifRoom");
        String base = "/api/v1/classrooms/" + r.roomId();

        // 1. Notice publication, assignment publication, form creation, and routine cancellation emit durable notifications
        mvc.perform(post(base + "/notices")
                        .header(HttpHeaders.AUTHORIZATION, r.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Midterm Room","body":"Room 301 at 10am","pinned":false}"""))
                .andExpect(status().isCreated());

        String asgJson = mvc.perform(post(base + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, r.teacherBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Project Phase 1","description":"Submit repo link"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long asgId = json.readTree(asgJson).get("id").asLong();
        mvc.perform(post(base + "/assignments/" + asgId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, r.teacherBearer()))
                .andExpect(status().isOk());

        mvc.perform(post(base + "/forms")
                        .header(HttpHeaders.AUTHORIZATION, r.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Group Registration","url":"https://forms.example/reg"}"""))
                .andExpect(status().isCreated());

        long subjId = createSubject(r.roomId(), r.crBearer(), "CSE3220");
        long slotId = createSlot(r.roomId(), r.crBearer(), r.secAId(), DayOfWeek.THURSDAY, "09:00", "10:00", "301", subjId);
        mvc.perform(post(base + "/routine/slots/" + slotId + "/exceptions")
                        .header(HttpHeaders.AUTHORIZATION, r.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-12-10","type":"CANCELLED","note":"Holiday"}"""))
                .andExpect(status().isOk());

        String allNotifs = mvc.perform(get(base + "/notifications")
                        .header(HttpHeaders.AUTHORIZATION, r.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[*].eventType").value(hasItem("NOTICE_PUBLISHED")))
                .andExpect(jsonPath("$[*].eventType").value(hasItem("ASSIGNMENT_PUBLISHED")))
                .andExpect(jsonPath("$[*].eventType").value(hasItem("FORM_PUBLISHED")))
                .andExpect(jsonPath("$[*].eventType").value(hasItem("ROUTINE_EXCEPTION")))
                .andReturn().getResponse().getContentAsString();

        JsonNode notifArray = json.readTree(allNotifs);
        long oldestId = notifArray.get(notifArray.size() - 1).get("id").asLong();

        // Catch-up via ?afterId= returns only newer notifications without duplicates
        mvc.perform(get(base + "/notifications?afterId=" + oldestId)
                        .header(HttpHeaders.AUTHORIZATION, r.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        // 2. E13 Private comment notification filtering: Ana sends PRIVATE comment ONLY to Ben (excluding Chen & Teacher)
        mvc.perform(post(base + "/assignments/" + asgId + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, r.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"PrivateSecretSnippetXYZ","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(r.ben().getId())))
                .andExpect(status().isCreated());

        // Ben receives the private notification
        mvc.perform(get(base + "/notifications")
                        .header(HttpHeaders.AUTHORIZATION, r.benBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].eventType").value(hasItem("PRIVATE_COMMENT_POSTED")))
                .andExpect(jsonPath("$[0].message").value(containsString("PrivateSecretSnippetXYZ")));

        // Excluded student Chen and unincluded assignment Teacher NEVER see the private notification or snippet
        mvc.perform(get(base + "/notifications")
                        .header(HttpHeaders.AUTHORIZATION, r.chenBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].eventType").value(not(hasItem("PRIVATE_COMMENT_POSTED"))))
                .andExpect(jsonPath("$[*].message").value(not(hasItem(containsString("PrivateSecretSnippetXYZ")))));

        mvc.perform(get(base + "/notifications")
                        .header(HttpHeaders.AUTHORIZATION, r.teacherBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].eventType").value(not(hasItem("PRIVATE_COMMENT_POSTED"))))
                .andExpect(jsonPath("$[*].message").value(not(hasItem(containsString("PrivateSecretSnippetXYZ")))));

        assertThat(notificationRepository.count()).isEqualTo(5);
    }

    // ---- Fixtures ----

    private record RoomMembers(
            long roomId, long secAId,
            User cr, String crBearer,
            User teacher, String teacherBearer,
            User ana, String anaBearer,
            User ben, String benBearer,
            User chen, String chenBearer) { }

    private RoomMembers createRoomWithMembers(String prefix) throws Exception {
        User cr = auth.createUser(RoleName.STUDENT);
        String crBearer = auth.bearer(cr);
        String res = mvc.perform(post("/api/v1/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","role":"CR"}""".formatted(prefix + "-" + shortId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode room = json.readTree(res);
        long roomId = room.get("id").asLong();
        String studentKey = room.get("studentKey").asText();

        String ws = mvc.perform(get("/api/v1/classrooms/" + roomId)
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long secAId = json.readTree(ws).get("sections").get(0).get("id").asLong();

        User teacher = auth.createUser(RoleName.TEACHER);
        String teacherBearer = auth.bearer(teacher);
        String inv = mvc.perform(post("/api/v1/classrooms/" + roomId + "/teacher-invite")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = json.readTree(inv).get("token").asText();
        mvc.perform(post("/api/v1/classrooms/teacher-invite/redeem")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s"}""".formatted(token)))
                .andExpect(status().isOk());

        User ana = auth.createUser(RoleName.STUDENT);
        String anaBearer = auth.bearer(ana);
        joinAndApprove(roomId, studentKey, crBearer, ana, anaBearer);

        User ben = auth.createUser(RoleName.STUDENT);
        String benBearer = auth.bearer(ben);
        joinAndApprove(roomId, studentKey, crBearer, ben, benBearer);

        User chen = auth.createUser(RoleName.STUDENT);
        String chenBearer = auth.bearer(chen);
        joinAndApprove(roomId, studentKey, crBearer, chen, chenBearer);

        return new RoomMembers(
                roomId, secAId, cr, crBearer, teacher, teacherBearer,
                ana, anaBearer, ben, benBearer, chen, chenBearer);
    }

    private void joinAndApprove(long roomId, String studentKey, String crBearer, User student, String studentBearer)
            throws Exception {
        mvc.perform(post("/api/v1/classrooms/join")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s"}""".formatted(studentKey)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/classrooms/" + roomId + "/requests/" + student.getId() + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isNoContent());
    }

    private long addSection(long roomId, String crBearer, String name) throws Exception {
        mvc.perform(post("/api/v1/classrooms/" + roomId + "/sections")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s"}""".formatted(name)))
                .andExpect(status().isCreated());
        String ws = mvc.perform(get("/api/v1/classrooms/" + roomId)
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        for (JsonNode s : json.readTree(ws).get("sections")) {
            if (name.equals(s.get("name").asText())) {
                return s.get("id").asLong();
            }
        }
        throw new IllegalStateException("Section not found: " + name);
    }

    private long createSubject(long roomId, String crBearer, String code) throws Exception {
        String res = mvc.perform(post("/api/v1/classrooms/" + roomId + "/routine/subjects")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","title":"Software Proj","teacherIds":[]}""".formatted(code + shortId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private long createSlot(long roomId, String crBearer, long sectionId, DayOfWeek day,
                            String start, String end, String room, long subjectId) throws Exception {
        String res = mvc.perform(post("/api/v1/classrooms/" + roomId + "/routine/slots")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"%s","startTime":"%s","endTime":"%s","room":"%s","subjectId":%d}"""
                                .formatted(sectionId, day.name(), start, end, room, subjectId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 6);
    }
}
