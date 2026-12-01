package edu.kuet.classsync.assignment.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class AssignmentControllerIT {

    @Autowired MockMvc mvc;
    @Autowired TestAuthHelper auth;
    @Autowired SubjectRepository subjectRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired SubmissionRepository submissionRepository;
    @Autowired CommentRepository commentRepository;

    private Subject subjectA;
    private Subject subjectB;

    @BeforeEach
    void setupSubjects() {
        commentRepository.deleteAll();
        submissionRepository.deleteAll();
        assignmentRepository.deleteAll();
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        subjectA = subjectRepository.save(new Subject("AAA-" + suffix, "Algorithms", Set.of()));
        subjectB = subjectRepository.save(new Subject("BBB-" + suffix, "Databases", Set.of()));
    }

    @Test
    void teacherCreatesPublishes_studentCompletes_flow() throws Exception {
        User teacher = auth.createUser(RoleName.TEACHER);
        User student = auth.createUser(RoleName.STUDENT);
        String teacherBearer = auth.bearer(teacher);
        String studentBearer = auth.bearer(student);

        String createdJson = mvc.perform(post("/api/v1/assignments")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"ER Diagram","description":"Normalize to BCNF","subjectId":%d,"dueAt":"2026-12-20T12:00:00Z","link":"https://example.com/er"}"""
                                .formatted(subjectB.getId())))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.subject.code").value(subjectB.getCode()))
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(createdJson, "$.id");

        // Student cannot see DRAFT assignment
        mvc.perform(get("/api/v1/assignments/" + id).header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isNotFound());

        // Teacher publishes
        mvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        // Student sees it under status=pending
        mvc.perform(get("/api/v1/assignments?status=pending").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id))
                .andExpect(jsonPath("$.content[0].completedByMe").value(false));

        // Student marks complete
        mvc.perform(post("/api/v1/assignments/" + id + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.student.id").value(student.getId()));

        // Student now sees it under status=completed
        mvc.perform(get("/api/v1/assignments?status=completed").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].completedByMe").value(true))
                .andExpect(jsonPath("$.content[0].completedCount").value(1));

        // Teacher inspects submissions
        mvc.perform(get("/api/v1/assignments/" + id + "/submissions")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].student.id").value(student.getId()));

        // Student undoes completion
        mvc.perform(delete("/api/v1/assignments/" + id + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/assignments?status=pending").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void create_asStudent_returns403() throws Exception {
        mvc.perform(post("/api/v1/assignments")
                        .header(HttpHeaders.AUTHORIZATION, auth.bearer(RoleName.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Hack","subjectId":%d}""".formatted(subjectA.getId())))
                .andExpect(status().isForbidden());
    }

    @Test
    void closeAssignment_blocksEditAndCompletion_returns400() throws Exception {
        String crBearer = auth.bearer(RoleName.CR);
        String studentBearer = auth.bearer(RoleName.STUDENT);

        String body = mvc.perform(post("/api/v1/assignments")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"SRS Draft","subjectId":%d}""".formatted(subjectA.getId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.id");

        mvc.perform(post("/api/v1/assignments/" + id + "/publish").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/assignments/" + id + "/close").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mvc.perform(put("/api/v1/assignments/" + id)
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Edited","subjectId":%d}""".formatted(subjectA.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Assignment is closed"));

        mvc.perform(post("/api/v1/assignments/" + id + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isBadRequest());
    }

    @Test
    void list_filtersBySubjectAndSortsByDueNewestSubject() throws Exception {
        String teacherBearer = auth.bearer(RoleName.TEACHER);
        String studentBearer = auth.bearer(RoleName.STUDENT);

        String first = mvc.perform(post("/api/v1/assignments")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Later Due B","subjectId":%d,"dueAt":"2026-12-25T10:00:00Z"}"""
                                .formatted(subjectB.getId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer firstId = JsonPath.read(first, "$.id");

        String second = mvc.perform(post("/api/v1/assignments")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Earlier Due A","subjectId":%d,"dueAt":"2026-12-10T10:00:00Z"}"""
                                .formatted(subjectA.getId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer secondId = JsonPath.read(second, "$.id");

        mvc.perform(post("/api/v1/assignments/" + firstId + "/publish").header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/assignments/" + secondId + "/publish").header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk());

        // sort=due -> Earlier Due A first
        mvc.perform(get("/api/v1/assignments?sort=due").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Earlier Due A"))
                .andExpect(jsonPath("$.content[1].title").value("Later Due B"));

        // sort=newest -> second created first
        mvc.perform(get("/api/v1/assignments?sort=newest").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Earlier Due A"));

        // sort=subject -> AAA before BBB
        mvc.perform(get("/api/v1/assignments?sort=subject").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].subject.code").value(subjectA.getCode()));

        // subjectId filter
        mvc.perform(get("/api/v1/assignments?subjectId=" + subjectB.getId())
                        .header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Later Due B"));
    }
}
