package edu.kuet.classsync.common.config;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.entity.Submission;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.classroom.ClassroomDemoSeeder;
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
import java.util.LinkedHashMap;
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
 * Populates repeatable KUET CSE 3-2 sample data for live/local demos when
 * {@code app.demo-data=true} (env: {@code DEMO_DATA=true}).
 */
@Component
@Order(10)
@ConditionalOnProperty(name = "app.demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    public static final String DEMO_PASSWORD = "DemoPass123!";
    public static final String ADMIN_EMAIL = "admin@classsync.demo";
    public static final String CR_EMAIL = "cr@classsync.demo";
    public static final String CR2_EMAIL = "cr2@classsync.demo";
    public static final String TEACHER_EMAIL = "teacher@classsync.demo";
    public static final String NABIL_TEACHER_EMAIL = "nabil.teacher@classsync.demo";
    public static final String SHAWON_TEACHER_EMAIL = "shawon.teacher@classsync.demo";
    public static final String SHAWON_TEACHER_NAME = "Md. Nazirul Hasan Shawon Sir";
    private static final String LEGACY_SHAWON_EMAIL = "shaown.teacher@classsync.demo";
    public static final String STUDENT1_EMAIL = "student1@classsync.demo";
    public static final String STUDENT2_EMAIL = "student2@classsync.demo";
    public static final String ALIF_STUDENT_EMAIL = "alif@classsync.demo";
    public static final String SULAIMAN_STUDENT_EMAIL = "sulaiman@classsync.demo";
    public static final String RUSHO_STUDENT_EMAIL = "rusho@classsync.demo";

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
    private final ClassroomDemoSeeder classroomDemoSeeder;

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
            ClassFormRepository classFormRepository,
            ClassroomDemoSeeder classroomDemoSeeder) {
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
        this.classroomDemoSeeder = classroomDemoSeeder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Arrays.stream(RoleName.values()).forEach(this::ensureRole);

        ensureUser("Demo Admin", ADMIN_EMAIL, RoleName.ADMIN);
        User cr = ensureUser("Rafsun Riasat", CR_EMAIL, RoleName.CR);
        boolean cr2NewlyCreated = userRepository.findByEmail(User.normalizeEmail(CR2_EMAIL)).isEmpty();
        User cr2 = ensureUser("Farhan Sadik", CR2_EMAIL, RoleName.CR);
        User waliulSir = ensureUser("Waliul Sir", TEACHER_EMAIL, RoleName.TEACHER);
        User nabilSir = ensureUser("Nabil Faiyaz Sadi Sir", NABIL_TEACHER_EMAIL, RoleName.TEACHER);
        migrateLegacyShawonAccount();
        User shawonSir = ensureUser(SHAWON_TEACHER_NAME, SHAWON_TEACHER_EMAIL, RoleName.TEACHER);
        User student1 = ensureUser("Nadia Student", STUDENT1_EMAIL, RoleName.STUDENT);
        User student2 = ensureUser("Tariq Student", STUDENT2_EMAIL, RoleName.STUDENT);
        boolean alifNewlyCreated = userRepository.findByEmail(User.normalizeEmail(ALIF_STUDENT_EMAIL)).isEmpty();
        User alif = ensureUser("Alif Al Ahad", ALIF_STUDENT_EMAIL, RoleName.STUDENT);
        boolean sulaimanNewlyCreated = userRepository.findByEmail(User.normalizeEmail(SULAIMAN_STUDENT_EMAIL)).isEmpty();
        User sulaiman = ensureUser("Md. Sulaiman", SULAIMAN_STUDENT_EMAIL, RoleName.STUDENT);
        boolean rushoNewlyCreated = userRepository.findByEmail(User.normalizeEmail(RUSHO_STUDENT_EMAIL)).isEmpty();
        User rusho = ensureUser("Rusho Podder", RUSHO_STUDENT_EMAIL, RoleName.STUDENT);

        Map<String, Subject> subjects = new LinkedHashMap<>();
        subjects.put("CSE 3200", ensureSubject("CSE 3200", "System Development Project", List.of()));
        subjects.put("CSE 3209", ensureSubject("CSE 3209", "Artificial Intelligence", List.of(waliulSir)));
        subjects.put("CSE 3210", ensureSubject("CSE 3210", "Artificial Intelligence Laboratory", List.of(waliulSir)));
        subjects.put("CSE 3211", ensureSubject("CSE 3211", "Compiler Design", List.of()));
        subjects.put("CSE 3212", ensureSubject("CSE 3212", "Compiler Design Laboratory", List.of()));
        subjects.put("CSE 3217", ensureSubject("CSE 3217", "Mobile Computing", List.of()));
        subjects.put("CSE 3218", ensureSubject("CSE 3218", "Mobile Computing Laboratory", List.of()));
        subjects.put("CSE 3219", ensureSubject("CSE 3219", "Software Engineering and Project Management", List.of(nabilSir)));
        subjects.put("CSE 3220", ensureSubject("CSE 3220", "Software Engineering and Project Management Laboratory", List.of(shawonSir, nabilSir)));
        subjects.put("CSE 3230", ensureSubject("CSE 3230", "Technical Writing and Seminar", List.of()));
        subjects.put("HUM 3247", ensureSubject("HUM 3247", "Engineers and Society", List.of()));

        Subject seLab = subjects.get("CSE 3220");
        Subject ai = subjects.get("CSE 3209");
        Subject seTheory = subjects.get("CSE 3219");

        seedLegacyRoutineSlots(ai, seTheory, seLab, waliulSir, nabilSir, shawonSir);
        seedNotices(cr, waliulSir);
        seedAssignmentsAndComments(seLab, ai, seTheory, shawonSir, cr, student1);
        seedForms(cr);
        classroomDemoSeeder.seedKuetCse32Classroom(
                cr, cr2, cr2NewlyCreated,
                waliulSir, nabilSir, shawonSir,
                student1, student2,
                alif, alifNewlyCreated,
                sulaiman, sulaimanNewlyCreated,
                rusho, rushoNewlyCreated,
                subjects);

        log.info("Demo data check complete (users: {}, subjects: {}, routineSlots: {}, notices: {}, assignments: {}, forms: {})",
                userRepository.count(), subjectRepository.count(), routineSlotRepository.count(),
                noticeRepository.count(), assignmentRepository.count(), classFormRepository.count());
    }

    private Role ensureRole(RoleName roleName) {
        return roleRepository.findByName(roleName)
                .orElseGet(() -> roleRepository.save(new Role(roleName)));
    }

    /** Renames the earlier misspelt demo teacher account in place so linked slots/subjects stay intact. */
    private void migrateLegacyShawonAccount() {
        String target = User.normalizeEmail(SHAWON_TEACHER_EMAIL);
        if (userRepository.findByEmail(target).isPresent()) {
            return;
        }
        userRepository.findByEmail(User.normalizeEmail(LEGACY_SHAWON_EMAIL)).ifPresent(u -> {
            u.changeEmail(target);
            u.rename(SHAWON_TEACHER_NAME);
            userRepository.save(u);
        });
    }

    private User ensureUser(String name, String email, RoleName roleName) {
        String normalized = User.normalizeEmail(email);
        return userRepository.findByEmail(normalized).map(existing -> {
            if (!name.equals(existing.getName())) {
                existing.rename(name);
                return userRepository.save(existing);
            }
            return existing;
        }).orElseGet(() -> {
            Role role = ensureRole(roleName);
            return userRepository.save(User.builder()
                    .name(name)
                    .email(normalized)
                    .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
                    .role(role)
                    .build());
        });
    }

    private Subject ensureSubject(String code, String title, List<User> teachers) {
        Map<String, Subject> byCode = subjectRepository.findAllByOrderByCodeAsc().stream()
                .collect(Collectors.toMap(s -> s.getCode().toUpperCase(), Function.identity(), (a, b) -> a));
        Subject existing = byCode.get(code.toUpperCase());
        if (existing != null) {
            return existing;
        }
        return subjectRepository.save(new Subject(code, title, teachers));
    }

    private void seedLegacyRoutineSlots(Subject ai, Subject seTheory, Subject seLab,
                                        User waliulSir, User nabilSir, User shawonSir) {
        boolean hasLegacySlots = routineSlotRepository.findAllByOrderByDayAscStartTimeAsc().stream()
                .anyMatch(s -> s.getClassroom() == null);
        if (hasLegacySlots) {
            return;
        }
        routineSlotRepository.saveAll(List.of(
                new RoutineSlot(DayOfWeek.SUNDAY, LocalTime.of(8, 0), LocalTime.of(10, 30), "CSE-305", ai, waliulSir),
                new RoutineSlot(DayOfWeek.SUNDAY, LocalTime.of(10, 40), LocalTime.of(11, 30), "B-306", ai, waliulSir),
                new RoutineSlot(DayOfWeek.MONDAY, LocalTime.of(11, 30), LocalTime.of(12, 20), "B-102", seTheory, nabilSir),
                new RoutineSlot(DayOfWeek.MONDAY, LocalTime.of(14, 30), LocalTime.of(17, 0), "CSE-103", seLab, shawonSir),
                new RoutineSlot(DayOfWeek.TUESDAY, LocalTime.of(11, 30), LocalTime.of(12, 20), "B-306", seTheory, nabilSir),
                new RoutineSlot(DayOfWeek.THURSDAY, LocalTime.of(11, 30), LocalTime.of(12, 20), "B-102", seTheory, null)
        ));
    }

    private void seedNotices(User cr, User teacher) {
        if (!noticeRepository.findByClassroomIsNull().isEmpty()) {
            return;
        }
        noticeRepository.saveAll(List.of(
                new Notice(
                        "CT-2 Schedule: CSE 3209 Artificial Intelligence",
                        "Class Test 2 will be held on Tuesday at 10:40 AM in B-306 (SEC - A).",
                        true,
                        cr),
                new Notice(
                        "CSE 3220 Lab Milestone & Demo Guidelines",
                        "Upload your sprint artifacts and verify CI checks in CSE-103 before Monday 2:30 PM.",
                        false,
                        teacher),
                new Notice(
                        "Updated Room Note (SEC - A & SEC - B)",
                        "Courses marked with * are held in B-102 for SEC - A and B-502 for SEC - B.",
                        false,
                        cr)
        ));
    }

    private void seedAssignmentsAndComments(Subject seLab, Subject ai, Subject seTheory,
                                            User teacher, User cr, User student1) {
        boolean hasLegacyAssignments = assignmentRepository.findAll().stream()
                .anyMatch(a -> a.getClassroom() == null);
        if (hasLegacyAssignments) {
            return;
        }
        Instant now = Instant.now();

        Assignment erDiagram = assignmentRepository.save(Assignment.builder()
                .title("Search Heuristics & A* Lab Report")
                .description("Submit state-space diagrams and heuristics comparison for CSE 3209.")
                .subject(ai)
                .author(teacher)
                .dueAt(now.plus(5, ChronoUnit.DAYS))
                .link("https://demo.classsync.kuet.edu/assignments/cse3209-astar-guide")
                .status(AssignmentStatus.PUBLISHED)
                .build());

        Assignment srsDraft = assignmentRepository.save(Assignment.builder()
                .title("CSE 3220 Architecture & API Review")
                .description("Review REST conventions, design patterns, and test coverage before the demo.")
                .subject(seLab)
                .author(teacher)
                .dueAt(now.plus(10, ChronoUnit.DAYS))
                .link("https://demo.classsync.kuet.edu/assignments/cse3220-api-review")
                .status(AssignmentStatus.PUBLISHED)
                .build());

        assignmentRepository.save(Assignment.builder()
                .title("Design Patterns & Testing Checklist")
                .description("Draft worksheet ready to be published live by the instructor during demo.")
                .subject(seTheory)
                .author(teacher)
                .dueAt(now.plus(14, ChronoUnit.DAYS))
                .link("https://demo.classsync.kuet.edu/assignments/cse3219-patterns-checklist")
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
        boolean hasLegacyForms = classFormRepository.findAll().stream()
                .anyMatch(f -> f.getClassroom() == null);
        if (hasLegacyForms) {
            return;
        }
        classFormRepository.save(new ClassForm(
                "Project Team & Presentation Slot Registration",
                "Fill out your 3-member group details and preferred 15-minute presentation window.",
                "https://forms.demo.classsync.kuet.edu/project-presentation-slots",
                Instant.now().plus(14, ChronoUnit.DAYS),
                cr));
    }
}
