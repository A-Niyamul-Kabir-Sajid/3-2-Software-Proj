package edu.kuet.classsync.comment.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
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
class CommentControllerIT {

    @Autowired MockMvc mvc;
    @Autowired TestAuthHelper auth;
    @Autowired SubjectRepository subjectRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired SubmissionRepository submissionRepository;
    @Autowired CommentRepository commentRepository;

    private User teacher;
    private Assignment assignment;

    @BeforeEach
    void setup() {
        commentRepository.deleteAll();
        submissionRepository.deleteAll();
        assignmentRepository.deleteAll();
        teacher = auth.createUser(RoleName.TEACHER);
        String code = "CMT-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Subject subject = subjectRepository.save(new Subject(code, "Networks", Set.of(teacher)));
        assignment = assignmentRepository.save(Assignment.builder()
                .title("Subnetting")
                .subject(subject)
                .author(teacher)
                .status(AssignmentStatus.PUBLISHED)
                .build());
    }

    @Test
    void teacherOnlyComment_notVisibleToOtherStudent() throws Exception {
        String teacherBearer = auth.bearer(teacher);
        String studentABearer = auth.bearer(RoleName.STUDENT);
        String studentBBearer = auth.bearer(RoleName.STUDENT);

        mvc.perform(post("/api/v1/assignments/" + assignment.getId() + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"Public instructions","visibility":"PUBLIC"}"""))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION));

        mvc.perform(post("/api/v1/assignments/" + assignment.getId() + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, studentABearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"Private question from A","visibility":"TEACHER_ONLY"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("TEACHER_ONLY"));

        // Student A sees public + own TEACHER_ONLY comment
        mvc.perform(get("/api/v1/assignments/" + assignment.getId() + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, studentABearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Student B sees only public comment, NOT Student A's TEACHER_ONLY comment
        mvc.perform(get("/api/v1/assignments/" + assignment.getId() + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, studentBBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[*].text", not(hasItem("Private question from A"))));

        // Teacher sees both
        mvc.perform(get("/api/v1/assignments/" + assignment.getId() + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void deleteComment_byAuthorAndAdminSucceeds_andByNonAuthorReturns403() throws Exception {
        String studentBearer = auth.bearer(RoleName.STUDENT);
        String otherStudentBearer = auth.bearer(RoleName.STUDENT);
        String adminBearer = auth.bearer(RoleName.ADMIN);

        String body1 = mvc.perform(post("/api/v1/assignments/" + assignment.getId() + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"First comment","visibility":"PUBLIC"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer id1 = JsonPath.read(body1, "$.id");

        mvc.perform(delete("/api/v1/comments/" + id1)
                        .header(HttpHeaders.AUTHORIZATION, otherStudentBearer))
                .andExpect(status().isForbidden());

        mvc.perform(delete("/api/v1/comments/" + id1)
                        .header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isNoContent());

        String body2 = mvc.perform(post("/api/v1/assignments/" + assignment.getId() + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"Second comment","visibility":"PUBLIC"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer id2 = JsonPath.read(body2, "$.id");

        mvc.perform(delete("/api/v1/comments/" + id2)
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNoContent());
    }
}
