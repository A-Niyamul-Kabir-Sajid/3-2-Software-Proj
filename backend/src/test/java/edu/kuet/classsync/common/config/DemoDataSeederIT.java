package edu.kuet.classsync.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@TestPropertySource(properties = {
        "app.demo-data=true",
        "spring.datasource.url=jdbc:h2:mem:demoseeddb;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
class DemoDataSeederIT {

    @Autowired DemoDataSeeder demoDataSeeder;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired SubjectRepository subjectRepository;
    @Autowired RoutineSlotRepository routineSlotRepository;
    @Autowired NoticeRepository noticeRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired SubmissionRepository submissionRepository;
    @Autowired CommentRepository commentRepository;
    @Autowired ClassFormRepository classFormRepository;
    @Autowired MockMvc mvc;

    @Test
    void demoData_isSeededWhenFlagEnabled_andIdempotentOnRerun() {
        assertThat(userRepository.findByEmail(DemoDataSeeder.ADMIN_EMAIL))
                .isPresent()
                .get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.ADMIN)).isTrue();
                    assertThat(passwordEncoder.matches(DemoDataSeeder.DEMO_PASSWORD, u.getPasswordHash())).isTrue();
                });
        assertThat(userRepository.findByEmail(DemoDataSeeder.CR_EMAIL)).get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.CR)).isTrue();
                    assertThat(u.getName()).isEqualTo("Rafsun Riasat");
                });
        assertThat(userRepository.findByEmail(DemoDataSeeder.TEACHER_EMAIL)).get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.TEACHER)).isTrue();
                    assertThat(u.getName()).isEqualTo("Waliul Sir");
                });
        assertThat(userRepository.findByEmail(DemoDataSeeder.NABIL_TEACHER_EMAIL)).get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.TEACHER)).isTrue();
                    assertThat(u.getName()).isEqualTo("Nabil Faiyaz Sadi Sir");
                });
        assertThat(userRepository.findByEmail(DemoDataSeeder.SHAOWN_TEACHER_EMAIL)).get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.TEACHER)).isTrue();
                    assertThat(u.getName()).isEqualTo("Shaown Sir");
                });
        assertThat(userRepository.findByEmail(DemoDataSeeder.STUDENT1_EMAIL)).get()
                .matches(u -> u.hasRole(RoleName.STUDENT));
        assertThat(userRepository.findByEmail(DemoDataSeeder.STUDENT2_EMAIL)).get()
                .matches(u -> u.hasRole(RoleName.STUDENT));

        assertThat(subjectRepository.count()).isEqualTo(11);
        assertThat(routineSlotRepository.count()).isEqualTo(50);
        assertThat(noticeRepository.count()).isEqualTo(3);
        assertThat(assignmentRepository.count()).isEqualTo(3);
        assertThat(assignmentRepository.findAllByStatus(AssignmentStatus.PUBLISHED)).hasSize(2);
        assertThat(assignmentRepository.findAllByStatus(AssignmentStatus.DRAFT)).hasSize(1);
        assertThat(submissionRepository.count()).isEqualTo(1);
        assertThat(commentRepository.count()).isEqualTo(2);
        assertThat(classFormRepository.count()).isEqualTo(1);

        long usersBefore = userRepository.count();
        demoDataSeeder.run(new DefaultApplicationArguments());

        assertThat(userRepository.count()).isEqualTo(usersBefore);
        assertThat(subjectRepository.count()).isEqualTo(11);
        assertThat(routineSlotRepository.count()).isEqualTo(50);
        assertThat(noticeRepository.count()).isEqualTo(3);
        assertThat(assignmentRepository.count()).isEqualTo(3);
        assertThat(submissionRepository.count()).isEqualTo(1);
        assertThat(commentRepository.count()).isEqualTo(2);
        assertThat(classFormRepository.count()).isEqualTo(1);
    }

    @Test
    void demoCrAccount_canLoginViaApi() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(DemoDataSeeder.CR_EMAIL, DemoDataSeeder.DEMO_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(DemoDataSeeder.CR_EMAIL))
                .andExpect(jsonPath("$.user.name").value("Rafsun Riasat"))
                .andExpect(jsonPath("$.user.roles[0]").value("CR"));
    }
}
