package edu.kuet.classsync.rag.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@TestPropertySource(properties = "LLM_API_KEY=")
class AssistantControllerIT {

    @Autowired MockMvc mvc;
    @Autowired TestAuthHelper auth;
    @Autowired NoticeRepository noticeRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired RoutineSlotRepository routineSlotRepository;
    @Autowired SubjectRepository subjectRepository;

    @BeforeEach
    void clearClassContent() {
        routineSlotRepository.deleteAll();
        assignmentRepository.deleteAll();
        noticeRepository.deleteAll();
    }

    @Test
    void ask_question_returnsFallbackAnswerWithSourcesFromClassContent() throws Exception {
        User teacher = auth.createUser(RoleName.TEACHER);
        Subject subject = subjectRepository.saveAndFlush(
                new Subject("RAG" + UUID.randomUUID().toString().substring(0, 8), "Retrieval Systems", List.of()));
        Notice notice = noticeRepository.saveAndFlush(new Notice(
                "Sunday quiz update", "The quiz is moved to Monday.", false, teacher));
        Assignment assignment = assignmentRepository.saveAndFlush(Assignment.builder()
                .title("CSE3201 quiz review")
                .description("Review retrieval systems.")
                .subject(subject)
                .author(teacher)
                .status(AssignmentStatus.PUBLISHED)
                .build());
        routineSlotRepository.saveAndFlush(new RoutineSlot(
                DayOfWeek.SUNDAY, LocalTime.of(8, 0), LocalTime.of(10, 0),
                "B204", subject, teacher));

        String response = mvc.perform(post("/api/v1/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, auth.bearer(RoleName.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"When is the Sunday CSE3201 quiz and where is the room?"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("ANSWER"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Here is what I found")))
                .andReturn().getResponse().getContentAsString();

        List<String> sourceTypes = JsonPath.read(response, "$.sources[*].type");
        assertThat(sourceTypes).contains("NOTICE", "ASSIGNMENT", "ROUTINE");
        assertThat(JsonPath.<List<Integer>>read(response, "$.sources[*].id"))
                .contains(notice.getId().intValue(), assignment.getId().intValue());
    }

    @Test
    void ask_withoutToken_returns401() throws Exception {
        mvc.perform(post("/api/v1/assistant/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"What is in the routine?"}"""))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void ask_withBlankPrompt_returns400() throws Exception {
        mvc.perform(post("/api/v1/assistant/ask")
                        .header(HttpHeaders.AUTHORIZATION, auth.bearer(RoleName.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"  "}"""))
                .andExpect(status().isBadRequest());
    }
}
