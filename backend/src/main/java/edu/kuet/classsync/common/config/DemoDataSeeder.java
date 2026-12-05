package edu.kuet.classsync.common.config;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.entity.Submission;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.RoleRepository;
import edu.kuet.classsync.user.repository.UserRepository;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Populates repeatable sample data for live/local demos when {@code app.demo-data=true} (env: {@code DEMO_DATA=true}).
 * Note: sample chat messages can be added here once E4 ({@code chat_messages}) is merged into {@code develop}.
 */
@Component
@Order(10)
@ConditionalOnProperty(name = "app.demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    public static final String DEMO_PASSWORD = "DemoPass123!";
    public static final String ADMIN_EMAIL = "admin@classsync.demo";
    public static final String CR_EMAIL = "cr@classsync.demo";
    public static final String TEACHER_EMAIL = "teacher@classsync.demo";
    public static final String STUDENT1_EMAIL = "student1@classsync.demo";
    public static final String STUDENT2_EMAIL = "student2@classsync.demo";

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SubjectRepository subjectRepository;
    private final RoutineSlotRepository routineSlotRepository;
    private final NoticeRepository noticeRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final CommentRepository commentRepository;
    private final ClassFormRepository classFormRepository;

    public DemoDataSeeder(
            RoleRepository roleRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            SubjectRepository subjectRepository,
            RoutineSlotRepository routineSlotRepository,
            NoticeRepository noticeRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            CommentRepository commentRepository,
            ClassFormRepository classFormRepository) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.subjectRepository = subjectRepository;
        this.routineSlotRepository = routineSlotRepository;
        this.noticeRepository = noticeRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.commentRepository = commentRepository;
        this.classFormRepository = classFormRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Arrays.stream(RoleName.values()).forEach(this::ensureRole);

        ensureUser("Demo Admin", ADMIN_EMAIL, RoleName.ADMIN);
        User cr = ensureUser("Rafi (CR)", CR_EMAIL, RoleName.CR);
        User teacher = ensureUser("Dr. Rahman", TEACHER_EMAIL, RoleName.TEACHER);
        User student1 = ensureUser("Nadia Student", STUDENT1_EMAIL, RoleName.STUDENT);
        ensureUser("Tariq Student", STUDENT2_EMAIL, RoleName.STUDENT);

        Subject se = ensureSubject("CSE 3220", "Software Engineering Project", teacher);
        Subject dbms = ensureSubject("CSE 3201", "Database Systems", teacher);
        Subject net = ensureSubject("CSE 3207", "Computer Networks", teacher);

        seedRoutineSlots(se, dbms, net, teacher);
        seedNotices(cr, teacher);
        seedAssignmentsAndComments(se, dbms, net, teacher, cr, student1);
        seedForms(cr);

        log.info("Demo data check complete (users: {}, subjects: {}, routineSlots: {}, notices: {}, assignments: {}, forms: {})",
                userRepository.count(), subjectRepository.count(), routineSlotRepository.count(),
                noticeRepository.count(), assignmentRepository.count(), classFormRepository.count());
    }

    private Role ensureRole(RoleName roleName) {
        return roleRepository.findByName(roleName)
                .orElseGet(() -> roleRepository.save(new Role(roleName)));
    }

    private User ensureUser(String name, String email, RoleName roleName) {
        String normalized = User.normalizeEmail(email);
        return userRepository.findByEmail(normalized).orElseGet(() -> {
            Role role = ensureRole(roleName);
            return userRepository.save(User.builder()
                    .name(name)
                    .email(normalized)
                    .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
                    .role(role)
                    .build());
        });
    }

    private Subject ensureSubject(String code, String title, User teacher) {
        Map<String, Subject> byCode = subjectRepository.findAllByOrderByCodeAsc().stream()
                .collect(Collectors.toMap(s -> s.getCode().toUpperCase(), Function.identity(), (a, b) -> a));
        Subject existing = byCode.get(code.toUpperCase());
        if (existing != null) {
            return existing;
        }
        return subjectRepository.save(new Subject(code, title, List.of(teacher)));
    }

    private void seedRoutineSlots(Subject se, Subject dbms, Subject net, User teacher) {
        if (routineSlotRepository.count() > 0) {
            return;
        }
        routineSlotRepository.saveAll(List.of(
                new RoutineSlot(DayOfWeek.SUNDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), "Room 301", dbms, teacher),
                new RoutineSlot(DayOfWeek.SUNDAY, LocalTime.of(10, 15), LocalTime.of(11, 15), "Room 301", net, teacher),
                new RoutineSlot(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(10, 30), "Lab 204", se, teacher),
                new RoutineSlot(DayOfWeek.TUESDAY, LocalTime.of(11, 0), LocalTime.of(12, 0), "Room 305", dbms, teacher),
                new RoutineSlot(DayOfWeek.WEDNESDAY, LocalTime.of(10, 0), LocalTime.of(11, 0), "Room 305", net, teacher),
                new RoutineSlot(DayOfWeek.THURSDAY, LocalTime.of(14, 0), LocalTime.of(16, 0), "Lab 204", se, teacher)
        ));
    }

    private void seedNotices(User cr, User teacher) {
        if (noticeRepository.count() > 0) {
            return;
        }
        noticeRepository.saveAll(List.of(
                new Notice(
                        "CT-2 Schedule: CSE 3201 Database Systems",
                        "Class Test 2 will be held on Tuesday at 11:00 AM in Room 305 covering ER modeling and normalization.",
                        true,
                        cr),
                new Notice(
                        "CSE 3220 Lab Milestone & Demo Guidelines",
                        "Upload your sprint artifacts and verify CI checks before Friday 5:00 PM in Lab 204.",
                        false,
                        teacher),
                new Notice(
                        "Updated Sunday Room Allocation",
                        "Sunday 10:15 AM Computer Networks lecture remains in Room 301 this week.",
                        false,
                        cr)
        ));
    }

    private void seedAssignmentsAndComments(Subject se, Subject dbms, Subject net,
                                            User teacher, User cr, User student1) {
        if (assignmentRepository.count() > 0) {
            return;
        }
        Instant now = Instant.now();

        Assignment erDiagram = assignmentRepository.save(Assignment.builder()
                .title("ER Diagram & Relational Schema for Library System")
                .description("Design a normalized 3NF schema and submit your PDF diagram.")
                .subject(dbms)
                .author(teacher)
                .dueAt(now.plus(5, ChronoUnit.DAYS))
                .link("https://example.edu/cse3201/er-guide")
                .status(AssignmentStatus.PUBLISHED)
                .build());

        Assignment srsDraft = assignmentRepository.save(Assignment.builder()
                .title("CSE 3220 Architecture & API Review")
                .description("Review REST conventions, design patterns, and test coverage before the demo.")
                .subject(se)
                .author(teacher)
                .dueAt(now.plus(10, ChronoUnit.DAYS))
                .status(AssignmentStatus.PUBLISHED)
                .build());

        assignmentRepository.save(Assignment.builder()
                .title("Subnetting & CIDR Practice Worksheet")
                .description("Draft worksheet ready to be published live by the instructor during demo.")
                .subject(net)
                .author(teacher)
                .dueAt(now.plus(14, ChronoUnit.DAYS))
                .status(AssignmentStatus.DRAFT)
                .build());

        submissionRepository.save(new Submission(erDiagram, student1, now.minus(2, ChronoUnit.HOURS)));

        commentRepository.saveAll(List.of(
                new Comment(
                        srsDraft,
                        cr,
                        "Please make sure Mermaid ER diagrams match the JPA table names.",
                        CommentVisibility.PUBLIC),
                new Comment(
                        srsDraft,
                        student1,
                        "Sir, can our team demo optional monitoring metrics on local compose if Render is slow?",
                        CommentVisibility.TEACHER_ONLY)
        ));
    }

    private void seedForms(User cr) {
        if (classFormRepository.count() > 0) {
            return;
        }
        classFormRepository.save(new ClassForm(
                "Project Team & Presentation Slot Registration",
                "Fill out your 3-member group details and preferred 15-minute presentation window.",
                "https://forms.gle/classsync-demo-form",
                Instant.now().plus(14, ChronoUnit.DAYS),
                cr));
    }
}
