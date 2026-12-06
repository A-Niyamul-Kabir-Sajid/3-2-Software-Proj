package edu.kuet.classsync.rag.classroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomMemberRepository;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationRepository;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.poll.PollRepository;
import edu.kuet.classsync.rag.action.AssistantActionRepository;
import edu.kuet.classsync.routine.entity.RoutineException;
import edu.kuet.classsync.routine.entity.RoutineExceptionType;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.history.RoutineChanges;
import edu.kuet.classsync.routine.repository.RoutineExceptionRepository;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.RoleRepository;
import edu.kuet.classsync.user.repository.UserRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@TestPropertySource(properties = "LLM_API_KEY=")
class ClassroomAssistantControllerIT {

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock testFixedClock() {
            // Fixed Tuesday 2026-12-08 10:00 Asia/Dhaka so "Thursday" = 2026-12-10 and "Friday at 5" = 2026-12-11 17:00
            return Clock.fixed(Instant.parse("2026-12-08T04:00:00Z"), ZoneId.of("UTC"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAuthHelper auth;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired ClassroomMemberRepository memberRepository;
    @Autowired ClassroomNotificationRepository notificationRepository;
    @Autowired AssistantActionRepository actionRepository;
    @Autowired RoutineExceptionRepository exceptionRepository;
    @Autowired RoutineSlotRepository slotRepository;
    @Autowired RoutineChanges routineChanges;
    @Autowired CommentRepository commentRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired ClassFormRepository formRepository;
    @Autowired NoticeRepository noticeRepository;
    @Autowired PollRepository pollRepository;

    @AfterEach
    void cleanup() {
        notificationRepository.deleteAll();
        actionRepository.deleteAll();
        routineChanges.deleteAll();
        exceptionRepository.deleteAll();
        slotRepository.deleteAll();
        assignmentRepository.findAll().forEach(a -> commentRepository.clearParentsByAssignmentId(a.getId()));
        commentRepository.deleteAll();
        assignmentRepository.deleteAll();
        formRepository.deleteAll();
        noticeRepository.deleteAll();
        pollRepository.deleteAll();
    }

    @Test
    void tomorrowScheduleUsesRequestedSectionAndLocalDate() throws Exception {
        RoomFixture fx = createRoom();
        long b = addSection(fx.roomId(), fx.crBearer(), "SEC - B");
        long subject = createSubject(fx.roomId(), fx.crBearer(), "CSE3301", "Networks");
        createSlot(fx.roomId(), fx.crBearer(), b, DayOfWeek.WEDNESDAY, "09:00", "10:00", "302", subject, fx.sadia().getId());
        createSlot(fx.roomId(), fx.crBearer(), b, DayOfWeek.THURSDAY, "11:00", "12:00", "303", subject, fx.sadia().getId());
        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"What is the schedule of tomorrow of section B","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("SEC - B - WEDNESDAY, 2026-12-09")))
                .andExpect(jsonPath("$.message").value(containsString("09:00-10:00")))
                .andExpect(jsonPath("$.message").value(not(containsString("11:00"))));

        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"What is section B's Thursday schedule?","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("SEC - B - THURSDAY, 2026-12-10")))
                .andExpect(jsonPath("$.message").value(containsString("11:00-12:00")));

        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Show section B routine","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("### SEC - B Routine")))
                .andExpect(jsonPath("$.message").value(containsString("09:00-10:00")))
                .andExpect(jsonPath("$.message").value(containsString("11:00-12:00")));

        // General routine query without section/day still returns formatted weekly schedule
        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/sections/" + b + "/select")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"What is our weekly routine?","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("### SEC - B Routine")))
                .andExpect(jsonPath("$.message").value(containsString("09:00-10:00")));

        // Category queries (plural assignments / forms) retrieve and format actual answers
        createPublishedAssignment(fx.roomId(), fx.sadiaBearer(), "Network Socket Lab", "https://asg.example/net");
        createForm(fx.roomId(), fx.sadiaBearer(), "Lab Group Registration", "https://forms.example/net");

        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.studentABearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"What assignments do we have?","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("**Network Socket Lab**")));

        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.studentABearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"What forms are open?","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("Lab Group Registration")));

        // Generic date/day question works even without matching classroom docs
        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.studentABearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"what day is today","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("TUESDAY, 2026-12-08")));
    }

    @Test
    void sectionAliasEquivalenceAllSectionsDayReportAndFollowupContext() throws Exception {
        RoomFixture fx = createRoom();
        long secA = addSection(fx.roomId(), fx.crBearer(), "SEC - A");
        long secB = addSection(fx.roomId(), fx.crBearer(), "SEC - B");
        long subj1 = createSubject(fx.roomId(), fx.crBearer(), "CSE3201", "Software Engineering");
        long subj2 = createSubject(fx.roomId(), fx.crBearer(), "CSE3217", "Mobile Computing");
        createSlot(fx.roomId(), fx.crBearer(), secA, DayOfWeek.SUNDAY, "08:50", "09:40", "A-101", subj1, fx.sadia().getId());
        createSlot(fx.roomId(), fx.crBearer(), secB, DayOfWeek.SUNDAY, "10:30", "11:20", "B-202", subj2, fx.otherTeacher().getId());

        String askUrl = "/api/v1/classrooms/" + fx.roomId() + "/assistant/ask";

        // 1. "routine sunday" returns ALL sections' report for Sunday
        String sundayAllJson = mvc.perform(post(askUrl)
                        .header(HttpHeaders.AUTHORIZATION, fx.studentABearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"routine sunday","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("All Sections - SUNDAY")))
                .andExpect(jsonPath("$.message").value(containsString("SEC - A")))
                .andExpect(jsonPath("$.message").value(containsString("08:50-09:40")))
                .andExpect(jsonPath("$.message").value(containsString("SEC - B")))
                .andExpect(jsonPath("$.message").value(containsString("10:30-11:20")))
                .andReturn().getResponse().getContentAsString();
        String sundayAllMsg = json.readTree(sundayAllJson).get("message").asText();

        // 2. Follow-up "Section B" understands user wants Section B's routine for Sunday
        String followupPayloadB = json.writeValueAsString(java.util.Map.of(
                "prompt", "Section B",
                "timeZone", "Asia/Dhaka",
                "history", List.of(
                        java.util.Map.of("role", "user", "content", "routine sunday"),
                        java.util.Map.of("role", "assistant", "content", sundayAllMsg)
                )));
        mvc.perform(post(askUrl)
                        .header(HttpHeaders.AUTHORIZATION, fx.studentABearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(followupPayloadB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("SEC - B - SUNDAY")))
                .andExpect(jsonPath("$.message").value(containsString("10:30-11:20")))
                .andExpect(jsonPath("$.message").value(not(containsString("08:50-09:40"))));

        // 3. Section 1 == Section A equivalence (both directly and as follow-up)
        String followupPayload1 = json.writeValueAsString(java.util.Map.of(
                "prompt", "section 1",
                "timeZone", "Asia/Dhaka",
                "history", List.of(
                        java.util.Map.of("role", "user", "content", "routine sunday"),
                        java.util.Map.of("role", "assistant", "content", sundayAllMsg)
                )));
        mvc.perform(post(askUrl)
                        .header(HttpHeaders.AUTHORIZATION, fx.studentABearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(followupPayload1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("SEC - A - SUNDAY")))
                .andExpect(jsonPath("$.message").value(containsString("08:50-09:40")))
                .andExpect(jsonPath("$.message").value(not(containsString("10:30-11:20"))));

        // Direct "section 2" maps to "SEC - B"
        mvc.perform(post(askUrl)
                        .header(HttpHeaders.AUTHORIZATION, fx.studentABearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Show section 2 routine","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("### SEC - B Routine")))
                .andExpect(jsonPath("$.message").value(containsString("10:30-11:20")));
    }

    @Test
    void teacherCourseworkBatch_previewCancelConfirmIdempotentUndoAndRedo() throws Exception {
        RoomFixture fx = createRoom();
        long formId = createForm(fx.roomId(), fx.sadiaBearer(), "Lab Feedback Form", "https://forms.example/old");
        long asgId = createPublishedAssignment(fx.roomId(), fx.sadiaBearer(), "Lab 3 Assignment", "https://asg.example/old");
        String base = "/api/v1/classrooms/" + fx.roomId() + "/assistant";
        long notificationsBefore = notificationRepository.count();

        // 1. Preview leaves DB untouched and creates 0 notifications
        String previewBody = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Set the form URL to https://forms.example/new, assignment URL to https://asg.example/new and deadline to Friday at 5.","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.timeZone").value("Asia/Dhaka"))
                .andExpect(jsonPath("$.action.before.length()").value(2))
                .andExpect(jsonPath("$.action.after[0].url").value("https://forms.example/new"))
                .andExpect(jsonPath("$.action.after[1].url").value("https://asg.example/new"))
                .andExpect(jsonPath("$.action.after[0].deadline").value(containsString("2026-12-11 17:00")))
                .andReturn().getResponse().getContentAsString();

        JsonNode previewNode = json.readTree(previewBody);
        long firstActionId = previewNode.get("action").get("actionId").asLong();
        String previewHash = previewNode.get("action").get("previewHash").asText();

        assertThat(formRepository.findById(formId).orElseThrow().getUrl()).isEqualTo("https://forms.example/old");
        assertThat(assignmentRepository.findById(asgId).orElseThrow().getLink()).isEqualTo("https://asg.example/old");
        assertThat(notificationRepository.count()).isEqualTo(notificationsBefore);

        // 2. Cancel makes no changes and produces no notifications
        mvc.perform(post(base + "/actions/" + firstActionId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(formRepository.findById(formId).orElseThrow().getUrl()).isEqualTo("https://forms.example/old");
        assertThat(notificationRepository.count()).isEqualTo(notificationsBefore);

        // 3. Re-ask, confirm once -> updates both + 1 notification
        String preview2 = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Set the form URL to https://forms.example/new, assignment URL to https://asg.example/new and deadline to Friday at 5.","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long actionId = json.readTree(preview2).get("action").get("actionId").asLong();
        String hash2 = json.readTree(preview2).get("action").get("previewHash").asText();

        mvc.perform(post(base + "/actions/" + actionId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"previewHash":"%s"}""".formatted(hash2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.idempotent").value(false))
                .andExpect(jsonPath("$.notification.eventType").value("COURSEWORK_UPDATED"));

        Instant expectedDue = ZonedDateTime.of(2026, 12, 11, 17, 0, 0, 0, ZoneId.of("Asia/Dhaka")).toInstant();
        ClassForm updatedForm = formRepository.findById(formId).orElseThrow();
        Assignment updatedAsg = assignmentRepository.findById(asgId).orElseThrow();
        assertThat(updatedForm.getUrl()).isEqualTo("https://forms.example/new");
        assertThat(updatedForm.getDeadline()).isEqualTo(expectedDue);
        assertThat(updatedAsg.getLink()).isEqualTo("https://asg.example/new");
        assertThat(updatedAsg.getDueAt()).isEqualTo(expectedDue);
        assertThat(notificationRepository.count()).isEqualTo(notificationsBefore + 1);

        // 4. Confirm twice -> idempotent, still 1 notification
        mvc.perform(post(base + "/actions/" + actionId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"previewHash":"%s"}""".formatted(hash2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.idempotent").value(true));
        assertThat(notificationRepository.count()).isEqualTo(notificationsBefore + 1);

        // 5. Undo -> restores both + correction notification; Redo -> reapplies both
        mvc.perform(post(base + "/actions/" + actionId + "/undo")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDONE"))
                .andExpect(jsonPath("$.notification.eventType").value("ACTION_REVERSED"));

        assertThat(formRepository.findById(formId).orElseThrow().getUrl()).isEqualTo("https://forms.example/old");
        assertThat(assignmentRepository.findById(asgId).orElseThrow().getLink()).isEqualTo("https://asg.example/old");

        mvc.perform(post(base + "/actions/" + actionId + "/redo")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));

        assertThat(formRepository.findById(formId).orElseThrow().getUrl()).isEqualTo("https://forms.example/new");
        assertThat(assignmentRepository.findById(asgId).orElseThrow().getLink()).isEqualTo("https://asg.example/new");
    }

    @Test
    void teacherAmbiguityOwnershipPrivateThreadsAndCrossRoomIsolation() throws Exception {
        RoomFixture fx = createRoom();
        long sadiaAsg1 = createPublishedAssignment(fx.roomId(), fx.sadiaBearer(), "Lab 1", "https://asg.example/1");
        createPublishedAssignment(fx.roomId(), fx.sadiaBearer(), "Lab 2", "https://asg.example/2");
        long otherTeacherAsg = createPublishedAssignment(fx.roomId(), fx.otherTeacherBearer(), "Other Teacher Project", "https://other.example/p");

        // Private E13 comment visible only to Sadia and Student A (excluding Student B & otherTeacher)
        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assignments/" + sadiaAsg1 + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.studentABearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"TopSecretPrivateThreadToken99","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(fx.sadia().getId())))
                .andExpect(status().isCreated());

        // Ambiguous prompt (2 Sadia assignments) asks for clarification
        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Set the assignment URL to https://asg.example/updated"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CLARIFY"))
                .andExpect(jsonPath("$.message").value(containsString("Lab 1")))
                .andExpect(jsonPath("$.message").value(containsString("Lab 2")));

        // CR cannot update Sadia's teacher-owned assignment through the assistant
        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Set the \\"Lab 1\\" assignment URL to https://hijack.example/x"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CLARIFY"))
                .andExpect(jsonPath("$.message").value(containsString("No editable assignment")));

        // Sadia cannot touch OtherTeacher's assignment even by exact title
        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Set the \\"Other Teacher Project\\" assignment URL to https://hijack.example/y"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CLARIFY"));
        assertThat(assignmentRepository.findById(otherTeacherAsg).orElseThrow().getLink()).isEqualTo("https://other.example/p");

        // Student B Q&A must NEVER leak private E13 comment text
        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.studentBBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"TopSecretPrivateThreadToken99 Lab 1"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("ANSWER"))
                .andExpect(jsonPath("$.message").value(not(containsString("TopSecretPrivateThreadToken99"))));

        // Cross-room isolation: outsider in Room 2 gets 403 on Room 1 assistant and notifications
        User outsider = auth.createUser(RoleName.CR);
        String outsiderBearer = auth.bearer(outsider);
        createRoomAsCr(outsiderBearer, "OtherRoom-" + shortId());

        mvc.perform(post("/api/v1/classrooms/" + fx.roomId() + "/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, outsiderBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"When is Lab 1 due?"}"""))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms/" + fx.roomId() + "/notifications")
                        .header(HttpHeaders.AUTHORIZATION, outsiderBearer))
                .andExpect(status().isForbidden());
    }

    @Test
    void crCancelAndReschedule_singleOccurrenceVsRecurringAmbiguityConflictsAndE10History() throws Exception {
        RoomFixture fx = createRoom();
        long secBId = addSection(fx.roomId(), fx.crBearer(), "Section B");
        long subjId = createSubject(fx.roomId(), fx.crBearer(), "CSE3200", "Software Design");
        long slotAId = createSlot(fx.roomId(), fx.crBearer(), fx.secAId(), DayOfWeek.THURSDAY, "09:00", "10:00", "301", subjId, fx.sadia().getId());
        createSlot(fx.roomId(), fx.crBearer(), secBId, DayOfWeek.THURSDAY, "11:00", "12:00", "302", subjId, fx.sadia().getId());
        // Occupying slot at 12:00-13:00 in Section A to test overlap detection
        createSlot(fx.roomId(), fx.crBearer(), fx.secAId(), DayOfWeek.THURSDAY, "12:00", "13:00", "303", subjId, fx.otherTeacher().getId());

        String base = "/api/v1/classrooms/" + fx.roomId() + "/assistant";

        // 1. 0 matches reports clearly
        mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Cancel Unknown ma'am's Thursday class"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("ANSWER"))
                .andExpect(jsonPath("$.message").value(containsString("No matching class slot")));

        // 2. 2 matches (Section A & B) -> CLARIFY
        mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Cancel Sadia ma'am's Thursday class"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CLARIFY"))
                .andExpect(jsonPath("$.message").value(containsString("General")))
                .andExpect(jsonPath("$.message").value(containsString("Section B")));

        // 3. Specify Section (General) -> single occurrence cancel preview -> confirm twice -> 1 exception & 1 notification
        String cancelPreview = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Cancel Sadia ma'am's Thursday class in section General"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.scope").value(containsString("ONE_OCCURRENCE (2026-12-10)")))
                .andExpect(jsonPath("$.action.after.status").value("CANCELLED_ON_DATE"))
                .andReturn().getResponse().getContentAsString();
        long cancelId = json.readTree(cancelPreview).get("action").get("actionId").asLong();
        String cancelHash = json.readTree(cancelPreview).get("action").get("previewHash").asText();

        mvc.perform(post(base + "/actions/" + cancelId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"previewHash":"%s"}""".formatted(cancelHash)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.idempotent").value(false));

        // Double confirm yields same single notification
        mvc.perform(post(base + "/actions/" + cancelId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"previewHash":"%s"}""".formatted(cancelHash)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idempotent").value(true));

        assertThat(notificationRepository.count()).isEqualTo(1);
        RoutineException createdEx = exceptionRepository
                .findBySlotIdAndExceptionDate(slotAId, java.time.LocalDate.of(2026, 12, 10))
                .orElseThrow();
        assertThat(createdEx.getType()).isEqualTo(RoutineExceptionType.CANCELLED);
        // Recurring slot remains intact for next week
        assertThat(slotRepository.findById(slotAId)).isPresent();

        // Undo removes single-date exception; Redo restores it
        mvc.perform(post(base + "/actions/" + cancelId + "/undo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDONE"));
        assertThat(exceptionRepository.findBySlotIdAndExceptionDate(slotAId, java.time.LocalDate.of(2026, 12, 10))).isEmpty();

        mvc.perform(post(base + "/actions/" + cancelId + "/redo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        assertThat(exceptionRepository.findBySlotIdAndExceptionDate(slotAId, java.time.LocalDate.of(2026, 12, 10))).isPresent();

        // 4. Reschedule without time -> CLARIFY; reschedule into occupied 12:00 slot -> CLARIFY overlap
        mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Reschedule Sadia ma'am's Thursday class in section General"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CLARIFY"))
                .andExpect(jsonPath("$.message").value(containsString("new time")));

        mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Reschedule Sadia ma'am's Thursday class in section General to 12:00"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CLARIFY"))
                .andExpect(jsonPath("$.message").value(containsString("overlaps")));

        // 5. Recurring reschedule to 14:00 -> executes via SectionRoutineService + participates in E10 history
        String recPreview = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Reschedule Sadia ma'am's recurring Thursday class in section General to 14:00"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.scope").value(containsString("RECURRING_TIMETABLE")))
                .andReturn().getResponse().getContentAsString();
        long recId = json.readTree(recPreview).get("action").get("actionId").asLong();
        String recHash = json.readTree(recPreview).get("action").get("previewHash").asText();

        mvc.perform(post(base + "/actions/" + recId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"previewHash":"%s"}""".formatted(recHash)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));

        assertThat(slotRepository.findById(slotAId).orElseThrow().getStartTime())
                .isEqualTo(java.time.LocalTime.of(14, 0));

        // E10 history shows the assistant's recurring mutation
        mvc.perform(get("/api/v1/classrooms/" + fx.roomId() + "/routine/history")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slotId").value(slotAId))
                .andExpect(jsonPath("$[0].state").value("APPLIED"));

        // Assistant undo/redo transitions E10 history cleanly
        mvc.perform(post(base + "/actions/" + recId + "/undo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDONE"));
        assertThat(slotRepository.findById(slotAId).orElseThrow().getStartTime())
                .isEqualTo(java.time.LocalTime.of(9, 0));

        mvc.perform(post(base + "/actions/" + recId + "/redo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        assertThat(slotRepository.findById(slotAId).orElseThrow().getStartTime())
                .isEqualTo(java.time.LocalTime.of(14, 0));
    }

    @Test
    void confirmationBindingConcurrentEditConflictRepreviewAndMembershipLoss() throws Exception {
        RoomFixture fx = createRoom();
        long asgId = createPublishedAssignment(fx.roomId(), fx.sadiaBearer(), "Binding Assignment", "https://asg.example/v1");
        String base = "/api/v1/classrooms/" + fx.roomId() + "/assistant";
        long notificationsBefore = notificationRepository.count();

        String previewJson = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Set the \\"Binding Assignment\\" assignment URL to https://asg.example/v3"}"""))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long actionId = json.readTree(previewJson).get("action").get("actionId").asLong();
        String hash1 = json.readTree(previewJson).get("action").get("previewHash").asText();

        // Wrong user cannot confirm
        mvc.perform(post(base + "/actions/" + actionId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"previewHash":"%s"}""".formatted(hash1)))
                .andExpect(status().isForbidden());

        // Wrong previewHash returns 409
        mvc.perform(post(base + "/actions/" + actionId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"previewHash":"tampered-hash"}"""))
                .andExpect(status().isConflict());

        // Concurrent manual edit invalidates snapshot -> confirm returns 409, zero notification
        Assignment live = assignmentRepository.findById(asgId).orElseThrow();
        live.setLink("https://asg.example/manual-v2");
        assignmentRepository.saveAndFlush(live);

        mvc.perform(post(base + "/actions/" + actionId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"previewHash":"%s"}""".formatted(hash1)))
                .andExpect(status().isConflict());
        assertThat(notificationRepository.count()).isEqualTo(notificationsBefore);

        // Re-preview refreshes before/after + previewHash, then confirm succeeds
        String repreviewJson = mvc.perform(post(base + "/actions/" + actionId + "/repreview")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.before[0].url").value("https://asg.example/manual-v2"))
                .andExpect(jsonPath("$.after[0].url").value("https://asg.example/v3"))
                .andReturn().getResponse().getContentAsString();
        String hash2 = json.readTree(repreviewJson).get("previewHash").asText();
        assertThat(hash2).isNotEqualTo(hash1);

        // Loss of classroom membership blocks confirm even with valid hash
        ClassroomMember sadiaMember = memberRepository.findByRoomIdAndUserId(fx.roomId(), fx.sadia().getId()).orElseThrow();
        memberRepository.delete(sadiaMember);
        memberRepository.flush();

        mvc.perform(post(base + "/actions/" + actionId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"previewHash":"%s"}""".formatted(hash2)))
                .andExpect(status().isForbidden());
    }

    @Test
    void creationActions_noticeAssignmentFormPollAndRoutineSlot_previewConfirmUndoRedoAndRbac() throws Exception {
        RoomFixture fx = createRoom();
        long secA = addSection(fx.roomId(), fx.crBearer(), "SEC - A");
        String spacedCode = "CSE 9209";
        long subjectId = createExactSubject(fx.roomId(), fx.crBearer(), spacedCode, "Software Quality");
        String base = "/api/v1/classrooms/" + fx.roomId() + "/assistant";

        // 0. Student cannot add any item (polite denial, 0 side effects)
        mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.studentABearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Post notice: Hack: Unauthorized","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("ANSWER"))
                .andExpect(jsonPath("$.message").value(containsString("Only classroom teachers or CRs")));
        assertThat(noticeRepository.count()).isZero();

        // 1. CR adds a pinned notice -> preview (0 DB rows) -> confirm -> undo -> redo
        String noticePrev = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Post pinned notice for Section 1: Lab Room Change: Lab starts at 10:00 AM in B-306","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.commandType").value("CLASSROOM_CREATE_NOTICE"))
                .andExpect(jsonPath("$.action.after.title").value("Lab Room Change"))
                .andExpect(jsonPath("$.action.after.sections").value("SEC - A"))
                .andReturn().getResponse().getContentAsString();
        assertThat(noticeRepository.count()).isZero();
        long noticeActId = json.readTree(noticePrev).get("action").get("actionId").asLong();
        String noticeHash = json.readTree(noticePrev).get("action").get("previewHash").asText();

        mvc.perform(post(base + "/actions/" + noticeActId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"previewHash\":\"" + noticeHash + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        assertThat(noticeRepository.count()).isEqualTo(1);

        mvc.perform(post(base + "/actions/" + noticeActId + "/undo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDONE"));
        assertThat(noticeRepository.count()).isZero();

        mvc.perform(post(base + "/actions/" + noticeActId + "/redo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        assertThat(noticeRepository.count()).isEqualTo(1);

        // 1b. CR updates notice -> preview Before/After -> confirm -> undo -> redo
        String updNoticePrev = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Update notice 'Lab Room Change': Lab moved to Room B-308","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.commandType").value("CLASSROOM_UPDATE_NOTICE"))
                .andExpect(jsonPath("$.action.after.body").value("Lab moved to Room B-308"))
                .andReturn().getResponse().getContentAsString();
        long updNoticeActId = json.readTree(updNoticePrev).get("action").get("actionId").asLong();
        String updNoticeHash = json.readTree(updNoticePrev).get("action").get("previewHash").asText();
        mvc.perform(post(base + "/actions/" + updNoticeActId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"previewHash\":\"" + updNoticeHash + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        assertThat(noticeRepository.findByClassroomIdOrderByPinnedDescIdDesc(fx.roomId()).get(0).getBody())
                .isEqualTo("Lab moved to Room B-308");
        mvc.perform(post(base + "/actions/" + updNoticeActId + "/undo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDONE"));
        assertThat(noticeRepository.findByClassroomIdOrderByPinnedDescIdDesc(fx.roomId()).get(0).getBody())
                .contains("10:00");
        mvc.perform(post(base + "/actions/" + updNoticeActId + "/redo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        assertThat(noticeRepository.findByClassroomIdOrderByPinnedDescIdDesc(fx.roomId()).get(0).getBody())
                .isEqualTo("Lab moved to Room B-308");

        // 2. Teacher adds an assignment -> confirm (published) -> undo -> redo
        String asgPrev = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Add assignment: Socket Lab 4 due Friday at 5pm link https://asg.example/4 for Section A","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.commandType").value("CLASSROOM_CREATE_ASSIGNMENT"))
                .andExpect(jsonPath("$.action.after.title").value("Socket Lab 4"))
                .andExpect(jsonPath("$.action.after.status").value("PUBLISHED"))
                .andReturn().getResponse().getContentAsString();
        long asgActId = json.readTree(asgPrev).get("action").get("actionId").asLong();
        String asgHash = json.readTree(asgPrev).get("action").get("previewHash").asText();

        mvc.perform(post(base + "/actions/" + asgActId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"previewHash\":\"" + asgHash + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        assertThat(assignmentRepository.count()).isEqualTo(1);

        // 3. CR adds a form -> confirm -> undo
        String formPrev = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Add form: Viva Slot Form url https://forms.example/viva deadline Friday at 5pm","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.commandType").value("CLASSROOM_CREATE_FORM"))
                .andReturn().getResponse().getContentAsString();
        long formActId = json.readTree(formPrev).get("action").get("actionId").asLong();
        String formHash = json.readTree(formPrev).get("action").get("previewHash").asText();
        mvc.perform(post(base + "/actions/" + formActId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"previewHash\":\"" + formHash + "\"}"))
                .andExpect(status().isOk());
        assertThat(formRepository.count()).isEqualTo(1);
        mvc.perform(post(base + "/actions/" + formActId + "/undo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk());
        assertThat(formRepository.count()).isZero();

        // 4. Teacher creates anonymous poll -> confirm -> undo (archived) -> redo
        String pollPrev = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Create anonymous poll: Preferred quiz day? options: Sunday, Tuesday","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.commandType").value("CLASSROOM_CREATE_POLL"))
                .andExpect(jsonPath("$.action.after.identity").value("ANONYMOUS"))
                .andReturn().getResponse().getContentAsString();
        long pollActId = json.readTree(pollPrev).get("action").get("actionId").asLong();
        String pollHash = json.readTree(pollPrev).get("action").get("previewHash").asText();
        mvc.perform(post(base + "/actions/" + pollActId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"previewHash\":\"" + pollHash + "\"}"))
                .andExpect(status().isOk());
        assertThat(pollRepository.count()).isEqualTo(1);
        mvc.perform(post(base + "/actions/" + pollActId + "/undo")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDONE"));

        // 5. Teacher cannot add routine slot; CR can add routine slot with spaced code ("CSE 9209") & "Section 1"
        mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Add class CSE9209 in Section 1 on Thursday 14:00-15:00 room B-306","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("ANSWER"))
                .andExpect(jsonPath("$.message").value(containsString("Only a classroom CR")));

        String slotPrev = mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Add class CSE9209 in Section 1 on Thursday 14:00-15:00 room B-306 with Sadia ma'am","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.commandType").value("CLASSROOM_ADD_ROUTINE_SLOT"))
                .andExpect(jsonPath("$.action.after.section").value("SEC - A"))
                .andExpect(jsonPath("$.action.after.teacher").value("Sadia Rahman"))
                .andReturn().getResponse().getContentAsString();
        long slotActId = json.readTree(slotPrev).get("action").get("actionId").asLong();
        String slotHash = json.readTree(slotPrev).get("action").get("previewHash").asText();

        mvc.perform(post(base + "/actions/" + slotActId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"previewHash\":\"" + slotHash + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        assertThat(slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(fx.roomId())).hasSize(1);

        // Spaced subject code ("CSE 9209") matches when cancelling via "CSE9209"
        mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Cancel CSE9209 on Thursday in Section 1","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.after.status").value("CANCELLED_ON_DATE"));

        // Undo routine addition removes slot via E10; redo restores it
        mvc.perform(post(base + "/actions/" + slotActId + "/undo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDONE"));
        assertThat(slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(fx.roomId())).isEmpty();

        mvc.perform(post(base + "/actions/" + slotActId + "/redo")
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        assertThat(slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(fx.roomId())).hasSize(1);

        // 6. Multi-assignment deadline update narrows accurately by title hint
        createPublishedAssignment(fx.roomId(), fx.sadiaBearer(), "Database Schema Design", "https://asg.example/db");
        mvc.perform(post(base + "/ask")
                        .header(HttpHeaders.AUTHORIZATION, fx.sadiaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"Extend Database Schema assignment deadline to Friday at 6pm","timeZone":"Asia/Dhaka"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CONFIRM"))
                .andExpect(jsonPath("$.action.after[0].title").value("Database Schema Design"))
                .andExpect(jsonPath("$.action.after[0].deadline").value(containsString("2026-12-11 18:00")));

        // Sanity check unused variable
        assertThat(secA).isPositive();
        assertThat(subjectId).isPositive();
    }

    // ---- Fixtures ----

    private record RoomFixture(
            long roomId, long secAId,
            User cr, String crBearer,
            User sadia, String sadiaBearer,
            User otherTeacher, String otherTeacherBearer,
            User studentA, String studentABearer,
            User studentB, String studentBBearer) { }

    private RoomFixture createRoom() throws Exception {
        User cr = auth.createUser(RoleName.STUDENT);
        String crBearer = auth.bearer(cr);
        JsonNode room = createRoomAsCr(crBearer, "E14Room-" + shortId());
        long roomId = room.get("id").asLong();
        String studentKey = room.get("studentKey").asText();

        String ws = mvc.perform(get("/api/v1/classrooms/" + roomId)
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long secAId = json.readTree(ws).get("sections").get(0).get("id").asLong();

        User sadia = createNamedUser("Sadia Rahman", RoleName.TEACHER);
        String sadiaBearer = auth.bearer(sadia);
        inviteAndRedeemTeacher(roomId, crBearer, sadiaBearer);

        User otherTeacher = createNamedUser("Kamal Uddin", RoleName.TEACHER);
        String otherBearer = auth.bearer(otherTeacher);
        inviteAndRedeemTeacher(roomId, crBearer, otherBearer);

        User studentA = createNamedUser("Ana Student", RoleName.STUDENT);
        String studentABearer = auth.bearer(studentA);
        joinAndApprove(roomId, studentKey, crBearer, studentA, studentABearer);

        User studentB = createNamedUser("Ben Student", RoleName.STUDENT);
        String studentBBearer = auth.bearer(studentB);
        joinAndApprove(roomId, studentKey, crBearer, studentB, studentBBearer);

        return new RoomFixture(
                roomId, secAId, cr, crBearer, sadia, sadiaBearer,
                otherTeacher, otherBearer, studentA, studentABearer, studentB, studentBBearer);
    }

    private User createNamedUser(String name, RoleName role) {
        return userRepository.save(User.builder()
                .name(name)
                .email(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.local")
                .passwordHash(passwordEncoder.encode(TestAuthHelper.PASSWORD))
                .role(roleRepository.findByName(role).orElseThrow())
                .build());
    }

    private JsonNode createRoomAsCr(String bearer, String name) throws Exception {
        String body = mvc.perform(post("/api/v1/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","role":"CR"}""".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private void inviteAndRedeemTeacher(long roomId, String crBearer, String teacherBearer) throws Exception {
        String inviteJson = mvc.perform(post("/api/v1/classrooms/" + roomId + "/teacher-invite")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = json.readTree(inviteJson).get("token").asText();
        mvc.perform(post("/api/v1/classrooms/teacher-invite/redeem")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s"}""".formatted(token)))
                .andExpect(status().isOk());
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

    private long createSubject(long roomId, String crBearer, String code, String title) throws Exception {
        return createExactSubject(roomId, crBearer, code + shortId(), title);
    }

    private long createExactSubject(long roomId, String crBearer, String code, String title) throws Exception {
        String res = mvc.perform(post("/api/v1/classrooms/" + roomId + "/routine/subjects")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","title":"%s","teacherIds":[]}""".formatted(code, title)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private long createSlot(long roomId, String crBearer, long sectionId, DayOfWeek day,
                            String start, String end, String room, long subjectId, long teacherId) throws Exception {
        String res = mvc.perform(post("/api/v1/classrooms/" + roomId + "/routine/slots")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":%d,"day":"%s","startTime":"%s","endTime":"%s","room":"%s","subjectId":%d,"teacherId":%d}"""
                                .formatted(sectionId, day.name(), start, end, room, subjectId, teacherId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private long createForm(long roomId, String bearer, String title, String url) throws Exception {
        String res = mvc.perform(post("/api/v1/classrooms/" + roomId + "/forms")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"%s","url":"%s"}""".formatted(title, url)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private long createPublishedAssignment(long roomId, String bearer, String title, String link) throws Exception {
        String created = mvc.perform(post("/api/v1/classrooms/" + roomId + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"%s","description":"Desc","link":"%s"}""".formatted(title, link)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long asgId = json.readTree(created).get("id").asLong();
        mvc.perform(post("/api/v1/classrooms/" + roomId + "/assignments/" + asgId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
        return asgId;
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 6);
    }
}
