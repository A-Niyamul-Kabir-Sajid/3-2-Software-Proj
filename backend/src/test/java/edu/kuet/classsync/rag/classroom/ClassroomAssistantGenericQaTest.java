package edu.kuet.classsync.rag.classroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.feed.ClassroomAuthorshipGuard;
import edu.kuet.classsync.classroom.feed.ClassroomCourseworkService;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationService;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.rag.action.AssistantActionRepository;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomAskRequest;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomAssistantReply;
import edu.kuet.classsync.rag.dto.AssistantReply;
import edu.kuet.classsync.rag.llm.FakeLlmClient;
import edu.kuet.classsync.rag.retrieval.DocumentCollector;
import edu.kuet.classsync.rag.retrieval.KeywordRetriever;
import edu.kuet.classsync.routine.repository.RoutineExceptionRepository;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.routine.service.SectionRoutineService;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClassroomAssistantGenericQaTest {

    @Mock CurrentUserProvider currentUser;
    @Mock ClassroomService classrooms;
    @Mock ClassroomAuthorshipGuard authorshipGuard;
    @Mock ClassroomCourseworkService courseworkService;
    @Mock SectionRoutineService routineService;
    @Mock RoutineSlotRepository slotRepository;
    @Mock RoutineExceptionRepository exceptionRepository;
    @Mock AssignmentRepository assignmentRepository;
    @Mock ClassFormRepository formRepository;
    @Mock AssistantActionRepository actionRepository;
    @Mock ClassroomNotificationService notificationService;
    @Mock DocumentCollector documentCollector;
    @Mock ClassroomMember member;
    @Mock Classroom room;

    @Test
    void ask_genericQuestionCallsConfiguredLlmEvenWithoutMatchingDocuments() {
        User student = User.builder()
                .name("Student")
                .email("s@test.local")
                .passwordHash("hash")
                .role(new Role(RoleName.STUDENT))
                .build();
        given(classrooms.requireMember(7L)).willReturn(member);
        given(member.getUser()).willReturn(student);
        given(member.getRoom()).willReturn(room);
        given(room.getName()).willReturn("KUET CSE 3-2");
        given(documentCollector.collectForClassroom(eq(7L), any())).willReturn(List.of());

        FakeLlmClient llm = new FakeLlmClient("Today is **Sunday, December 6, 2026**.");
        Clock fixed = Clock.fixed(Instant.parse("2026-12-06T05:18:00Z"), ZoneId.of("UTC"));
        ClassroomAssistantService service = new ClassroomAssistantService(
                currentUser, classrooms, authorshipGuard, courseworkService, routineService,
                slotRepository, exceptionRepository, assignmentRepository, formRepository,
                actionRepository, notificationService, documentCollector,
                new KeywordRetriever(documentCollector), llm, new ClassroomIntentParser(),
                new ObjectMapper(), fixed);

        ClassroomAssistantReply reply = service.ask(7L, new ClassroomAskRequest("what day is today", "Asia/Dhaka"));

        assertThat(reply.type()).isEqualTo(AssistantReply.Type.ANSWER);
        assertThat(reply.message()).isEqualTo("Today is **Sunday, December 6, 2026**.");
        assertThat(llm.userPrompt()).isEqualTo("what day is today");
        assertThat(llm.systemPrompt())
                .contains("KUET CSE 3-2")
                .contains("SUNDAY, 2026-12-06 11:18 (Asia/Dhaka)");
    }

    @Test
    void ask_followupQuestionPassesConversationHistoryToLlm() {
        User student = User.builder()
                .name("Student")
                .email("s2@test.local")
                .passwordHash("hash")
                .role(new Role(RoleName.STUDENT))
                .build();
        given(classrooms.requireMember(7L)).willReturn(member);
        given(member.getUser()).willReturn(student);
        given(member.getRoom()).willReturn(room);
        given(room.getName()).willReturn("KUET CSE 3-2");
        given(documentCollector.collectForClassroom(eq(7L), any())).willReturn(List.of());

        FakeLlmClient llm = new FakeLlmClient("It is due on Friday.");
        Clock fixed = Clock.fixed(Instant.parse("2026-12-06T05:18:00Z"), ZoneId.of("UTC"));
        ClassroomAssistantService service = new ClassroomAssistantService(
                currentUser, classrooms, authorshipGuard, courseworkService, routineService,
                slotRepository, exceptionRepository, assignmentRepository, formRepository,
                actionRepository, notificationService, documentCollector,
                new KeywordRetriever(documentCollector), llm, new ClassroomIntentParser(),
                new ObjectMapper(), fixed);

        var history = List.of(
                new ClassroomAssistantDtos.ChatTurn("user", "Tell me about Lab 3"),
                new ClassroomAssistantDtos.ChatTurn("assistant", "Lab 3 is about sockets."));
        ClassroomAssistantReply reply = service.ask(7L, new ClassroomAskRequest("When is it due?", "Asia/Dhaka", history));

        assertThat(reply.message()).isEqualTo("It is due on Friday.");
        assertThat(llm.systemPrompt())
                .contains("Recent conversation:")
                .contains("User: Tell me about Lab 3")
                .contains("Assistant: Lab 3 is about sockets.");
    }
}
