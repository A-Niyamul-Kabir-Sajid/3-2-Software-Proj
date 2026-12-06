package edu.kuet.classsync.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.classroom.feed.PostReferenceRepository;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationRepository;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.form.repository.FormResponseRepository;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.poll.PollRepository;
import edu.kuet.classsync.routine.repository.RoutineExceptionRepository;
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
    @Autowired RoutineExceptionRepository routineExceptionRepository;
    @Autowired NoticeRepository noticeRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired SubmissionRepository submissionRepository;
    @Autowired CommentRepository commentRepository;
    @Autowired ClassFormRepository classFormRepository;
    @Autowired FormResponseRepository formResponseRepository;
    @Autowired PollRepository pollRepository;
    @Autowired PostReferenceRepository postReferenceRepository;
    @Autowired ChatMessageRepository chatMessageRepository;
    @Autowired ClassroomNotificationRepository notificationRepository;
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
        assertThat(userRepository.findByEmail(DemoDataSeeder.CR2_EMAIL)).get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.CR)).isTrue();
                    assertThat(u.getName()).isEqualTo("Farhan Sadik");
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
        assertThat(userRepository.findByEmail(DemoDataSeeder.SHAWON_TEACHER_EMAIL)).get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.TEACHER)).isTrue();
                    assertThat(u.getName()).isEqualTo("Md. Nazirul Hasan Shawon Sir");
                });
        assertThat(userRepository.findByEmail(DemoDataSeeder.STUDENT1_EMAIL)).get()
                .matches(u -> u.hasRole(RoleName.STUDENT));
        assertThat(userRepository.findByEmail(DemoDataSeeder.STUDENT2_EMAIL)).get()
                .matches(u -> u.hasRole(RoleName.STUDENT));
        assertThat(userRepository.findByEmail(DemoDataSeeder.ALIF_STUDENT_EMAIL)).get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.STUDENT)).isTrue();
                    assertThat(u.getName()).isEqualTo("Alif Al Ahad");
                });
        assertThat(userRepository.findByEmail(DemoDataSeeder.SULAIMAN_STUDENT_EMAIL)).get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.STUDENT)).isTrue();
                    assertThat(u.getName()).isEqualTo("Md. Sulaiman");
                });
        assertThat(userRepository.findByEmail(DemoDataSeeder.RUSHO_STUDENT_EMAIL)).get()
                .satisfies(u -> {
                    assertThat(u.hasRole(RoleName.STUDENT)).isTrue();
                    assertThat(u.getName()).isEqualTo("Rusho Podder");
                });

        assertThat(subjectRepository.count()).isEqualTo(11);
        assertThat(routineSlotRepository.count()).isEqualTo(50);
        assertThat(routineExceptionRepository.count()).isEqualTo(2);
        assertThat(noticeRepository.count()).isEqualTo(9);
        assertThat(assignmentRepository.count()).isEqualTo(11);
        assertThat(assignmentRepository.findAllByStatus(AssignmentStatus.PUBLISHED)).hasSize(7);
        assertThat(assignmentRepository.findAllByStatus(AssignmentStatus.DRAFT)).hasSize(3);
        assertThat(assignmentRepository.findAllByStatus(AssignmentStatus.CLOSED)).hasSize(1);
        assertThat(assignmentRepository.findAll())
                .allSatisfy(a -> assertThat(a.getLink()).startsWith("https://"));
        assertThat(submissionRepository.count()).isEqualTo(14);
        assertThat(commentRepository.count()).isEqualTo(14);
        assertThat(classFormRepository.count()).isEqualTo(6);
        assertThat(classFormRepository.findAll())
                .allSatisfy(f -> assertThat(f.getUrl()).startsWith("https://"));
        assertThat(formResponseRepository.count()).isEqualTo(11);
        assertThat(pollRepository.count()).isEqualTo(4);
        assertThat(postReferenceRepository.count()).isEqualTo(3);
        assertThat(chatMessageRepository.count()).isEqualTo(11);
        assertThat(notificationRepository.count()).isEqualTo(8);

        assertThat(classroomSlotTeacherClashes()).isEmpty();

        long usersBefore = userRepository.count();
        demoDataSeeder.run(new DefaultApplicationArguments());

        assertThat(userRepository.count()).isEqualTo(usersBefore);
        assertThat(subjectRepository.count()).isEqualTo(11);
        assertThat(routineSlotRepository.count()).isEqualTo(50);
        assertThat(routineExceptionRepository.count()).isEqualTo(2);
        assertThat(noticeRepository.count()).isEqualTo(9);
        assertThat(assignmentRepository.count()).isEqualTo(11);
        assertThat(submissionRepository.count()).isEqualTo(14);
        assertThat(commentRepository.count()).isEqualTo(14);
        assertThat(classFormRepository.count()).isEqualTo(6);
        assertThat(formResponseRepository.count()).isEqualTo(11);
        assertThat(pollRepository.count()).isEqualTo(4);
        assertThat(postReferenceRepository.count()).isEqualTo(3);
        assertThat(chatMessageRepository.count()).isEqualTo(11);
        assertThat(notificationRepository.count()).isEqualTo(8);
    }

    /** Pairs of classroom routine slots where the same teacher overlaps on the same day. */
    private java.util.List<String> classroomSlotTeacherClashes() {
        java.util.List<edu.kuet.classsync.routine.entity.RoutineSlot> slots = routineSlotRepository.findAll().stream()
                .filter(s -> s.getClassroom() != null && s.getTeacher() != null)
                .toList();
        java.util.List<String> clashes = new java.util.ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            for (int j = i + 1; j < slots.size(); j++) {
                var a = slots.get(i);
                var b = slots.get(j);
                if (a.getTeacher().getId().equals(b.getTeacher().getId())
                        && a.getDay() == b.getDay()
                        && a.getStartTime().isBefore(b.getEndTime())
                        && b.getStartTime().isBefore(a.getEndTime())) {
                    clashes.add(a.getDay() + " " + a.getStartTime() + " vs " + b.getStartTime());
                }
            }
        }
        return clashes;
    }

    @Test
    void demoAccounts_canLoginViaApi() throws Exception {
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

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(DemoDataSeeder.CR2_EMAIL, DemoDataSeeder.DEMO_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(DemoDataSeeder.CR2_EMAIL))
                .andExpect(jsonPath("$.user.name").value("Farhan Sadik"))
                .andExpect(jsonPath("$.user.roles[0]").value("CR"));

        for (String[] student : new String[][] {
                {DemoDataSeeder.ALIF_STUDENT_EMAIL, "Alif Al Ahad"},
                {DemoDataSeeder.SULAIMAN_STUDENT_EMAIL, "Md. Sulaiman"},
                {DemoDataSeeder.RUSHO_STUDENT_EMAIL, "Rusho Podder"}
        }) {
            mvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"%s","password":"%s"}
                                    """.formatted(student[0], DemoDataSeeder.DEMO_PASSWORD)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty())
                    .andExpect(jsonPath("$.user.name").value(student[1]))
                    .andExpect(jsonPath("$.user.roles[0]").value("STUDENT"));
        }
    }
}
