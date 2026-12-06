package edu.kuet.classsync.classroom;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.entity.Submission;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.classroom.feed.FeedItemType;
import edu.kuet.classsync.classroom.feed.PostReference;
import edu.kuet.classsync.classroom.feed.PostReferenceRepository;
import edu.kuet.classsync.classroom.notification.ClassroomNotification;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationRepository;
import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.entity.FormResponse;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.form.repository.FormResponseRepository;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.poll.Poll;
import edu.kuet.classsync.poll.PollBallot;
import edu.kuet.classsync.poll.PollBallotRepository;
import edu.kuet.classsync.poll.PollIdentityMode;
import edu.kuet.classsync.poll.PollOption;
import edu.kuet.classsync.poll.PollRepository;
import edu.kuet.classsync.poll.PollResultVisibility;
import edu.kuet.classsync.poll.PollStatus;
import edu.kuet.classsync.poll.PollVoterRecord;
import edu.kuet.classsync.poll.PollVoterRecordRepository;
import edu.kuet.classsync.routine.entity.RoutineException;
import edu.kuet.classsync.routine.entity.RoutineExceptionType;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.repository.RoutineExceptionRepository;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds a realistic, long-running KUET CSE 3rd Year 2nd Term demo classroom ({@code SEC - A} &
 * {@code SEC - B}) with CR, teachers, students, 44 weekly timetable slots, dated exceptions,
 * tagged notices, multi-status assignments with dummy URLs, completions, threaded public/private
 * discussions, forms, polls with votes, post references, chat history, and notifications.
 */
@Component
public class ClassroomDemoSeeder {

    public static final String DEMO_ROOM_NAME = "KUET CSE 3-2";
    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");

    private final ClassroomRepository rooms;
    private final ClassSectionRepository sections;
    private final ClassroomMemberRepository members;
    private final RoutineSlotRepository slots;
    private final RoutineExceptionRepository routineExceptions;
    private final NoticeRepository notices;
    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final CommentRepository comments;
    private final ClassFormRepository forms;
    private final FormResponseRepository formResponses;
    private final PollRepository polls;
    private final PollVoterRecordRepository pollVoterRecords;
    private final PollBallotRepository pollBallots;
    private final PostReferenceRepository postReferences;
    private final ChatMessageRepository chatMessages;
    private final ClassroomNotificationRepository notifications;

    ClassroomDemoSeeder(
            ClassroomRepository rooms,
            ClassSectionRepository sections,
            ClassroomMemberRepository members,
            RoutineSlotRepository slots,
            RoutineExceptionRepository routineExceptions,
            NoticeRepository notices,
            AssignmentRepository assignments,
            SubmissionRepository submissions,
            CommentRepository comments,
            ClassFormRepository forms,
            FormResponseRepository formResponses,
            PollRepository polls,
            PollVoterRecordRepository pollVoterRecords,
            PollBallotRepository pollBallots,
            PostReferenceRepository postReferences,
            ChatMessageRepository chatMessages,
            ClassroomNotificationRepository notifications) {
        this.rooms = rooms;
        this.sections = sections;
        this.members = members;
        this.slots = slots;
        this.routineExceptions = routineExceptions;
        this.notices = notices;
        this.assignments = assignments;
        this.submissions = submissions;
        this.comments = comments;
        this.forms = forms;
        this.formResponses = formResponses;
        this.polls = polls;
        this.pollVoterRecords = pollVoterRecords;
        this.pollBallots = pollBallots;
        this.postReferences = postReferences;
        this.chatMessages = chatMessages;
        this.notifications = notifications;
    }

    @Transactional
    public void seedKuetCse32Classroom(
            User cr,
            User cr2,
            boolean cr2NewlyCreated,
            User waliulSir,
            User nabilSir,
            User shawonSir,
            User student1,
            User student2,
            User alif,
            boolean alifNewlyCreated,
            User sulaiman,
            boolean sulaimanNewlyCreated,
            User rusho,
            boolean rushoNewlyCreated,
            Map<String, Subject> subjects) {
        Classroom room = rooms.findFirstByCreatorIdAndNameAndLegacyMarkerIsNull(cr.getId(), DEMO_ROOM_NAME)
                .orElseGet(() -> rooms.save(new Classroom(DEMO_ROOM_NAME, cr)));

        ClassSection secA = ensureSection(room, "SEC - A");
        ClassSection secB = ensureSection(room, "SEC - B");

        boolean freshContent = notices.findByClassroomIdOrderByPinnedDescIdDesc(room.getId()).isEmpty()
                && assignments.findByClassroomIdOrderByIdDesc(room.getId()).isEmpty();

        // Only add initial members when the classroom is first created/upgraded or when a new demo account is first created,
        // so subsequent demo restarts preserve manual departures and membership edits.
        if (freshContent) {
            assignSection(ensureMember(room, cr, RoleName.CR, true), secA);
            assignSection(ensureMember(room, cr2, RoleName.CR, true), secB);
            ensureMember(room, waliulSir, RoleName.TEACHER, true);
            ensureMember(room, nabilSir, RoleName.TEACHER, true);
            ensureMember(room, shawonSir, RoleName.TEACHER, true);

            assignSection(ensureMember(room, student1, RoleName.STUDENT, true), secA);
            assignSection(ensureMember(room, alif, RoleName.STUDENT, true), secA);
            assignSection(ensureMember(room, sulaiman, RoleName.STUDENT, true), secB);
            assignSection(ensureMember(room, rusho, RoleName.STUDENT, true), secB);
            ensureMember(room, student2, RoleName.STUDENT, false);
        } else {
            if (cr2NewlyCreated) assignSection(ensureMember(room, cr2, RoleName.CR, true), secB);
            if (alifNewlyCreated) assignSection(ensureMember(room, alif, RoleName.STUDENT, true), secA);
            if (sulaimanNewlyCreated) assignSection(ensureMember(room, sulaiman, RoleName.STUDENT, true), secB);
            if (rushoNewlyCreated) assignSection(ensureMember(room, rusho, RoleName.STUDENT, true), secB);
        }

        List<RoutineSlot> roomSlots = slots.findByClassroomIdOrderByDayAscStartTimeAsc(room.getId());
        if (roomSlots.isEmpty()) {
            roomSlots = seedRoutineSlots(room, secA, secB, waliulSir, nabilSir, shawonSir, subjects);
        }
        seedRoutineExceptions(room, roomSlots, shawonSir);

        Instant now = Instant.now();
        List<Notice> seededNotices = seedClassroomNotices(room, secA, secB, cr, cr2, waliulSir, nabilSir, shawonSir, subjects);
        List<Assignment> seededAssignments = seedClassroomAssignmentsAndDiscussions(
                room, secA, secB, cr, cr2, waliulSir, nabilSir, shawonSir,
                student1, alif, sulaiman, rusho, subjects, now);
        List<ClassForm> seededForms = seedClassroomForms(
                room, secA, secB, cr, cr2, waliulSir, nabilSir, shawonSir,
                student1, alif, sulaiman, rusho, subjects, now);
        seedClassroomPolls(room, secA, secB, cr, waliulSir, nabilSir, shawonSir,
                student1, alif, sulaiman, rusho, subjects, now);
        seedPostReferences(room, cr, shawonSir, seededNotices, seededAssignments, seededForms);
        seedClassroomChat(room, cr, cr2, waliulSir, nabilSir, shawonSir, student1, alif, sulaiman, rusho);
        seedClassroomNotifications(room, secA, secB, cr, waliulSir, nabilSir, shawonSir, alif, sulaiman, rusho);
    }

    private List<RoutineSlot> seedRoutineSlots(
            Classroom room, ClassSection secA, ClassSection secB,
            User waliulSir, User nabilSir, User shawonSir, Map<String, Subject> subjects) {
        List<RoutineSlot> seeded = new ArrayList<>(44);
        // SEC - A (KUET CSE 3rd Year 2nd Term)
        add(seeded, room, secA, DayOfWeek.SUNDAY, 8, 0, 10, 30, "CSE-305", subjects.get("CSE 3210"), waliulSir);
        add(seeded, room, secA, DayOfWeek.SUNDAY, 10, 40, 11, 30, "B-306", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secA, DayOfWeek.SUNDAY, 11, 30, 12, 20, "B-306", subjects.get("CSE 3211"), null);
        add(seeded, room, secA, DayOfWeek.SUNDAY, 12, 20, 13, 10, "B-306", subjects.get("CSE 3217"), null);

        add(seeded, room, secA, DayOfWeek.MONDAY, 8, 0, 10, 30, "CSE-103", subjects.get("CSE 3218"), null);
        add(seeded, room, secA, DayOfWeek.MONDAY, 10, 40, 11, 30, "B-102", subjects.get("CSE 3217"), null);
        add(seeded, room, secA, DayOfWeek.MONDAY, 11, 30, 12, 20, "B-102", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secA, DayOfWeek.MONDAY, 12, 20, 13, 10, "B-102", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secA, DayOfWeek.MONDAY, 14, 30, 17, 0, "CSE-103", subjects.get("CSE 3220"), shawonSir);

        add(seeded, room, secA, DayOfWeek.TUESDAY, 8, 0, 10, 30, "CSE-305", subjects.get("CSE 3210"), waliulSir);
        add(seeded, room, secA, DayOfWeek.TUESDAY, 10, 40, 11, 30, "B-306", subjects.get("CSE 3209"), null); // (TR)
        add(seeded, room, secA, DayOfWeek.TUESDAY, 11, 30, 12, 20, "B-306", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secA, DayOfWeek.TUESDAY, 12, 20, 13, 10, "B-306", subjects.get("HUM 3247"), null);

        add(seeded, room, secA, DayOfWeek.WEDNESDAY, 8, 0, 10, 30, "CSE-103", subjects.get("CSE 3212"), null);
        add(seeded, room, secA, DayOfWeek.WEDNESDAY, 10, 40, 13, 10, "B-306", subjects.get("CSE 3200"), null);
        add(seeded, room, secA, DayOfWeek.WEDNESDAY, 14, 30, 15, 20, "B-306", subjects.get("HUM 3247"), null);
        add(seeded, room, secA, DayOfWeek.WEDNESDAY, 15, 20, 16, 10, "B-306", subjects.get("CSE 3211"), null);

        add(seeded, room, secA, DayOfWeek.THURSDAY, 9, 40, 10, 30, "B-102", subjects.get("HUM 3247"), null);
        add(seeded, room, secA, DayOfWeek.THURSDAY, 10, 40, 11, 30, "B-102", subjects.get("CSE 3217"), null);
        add(seeded, room, secA, DayOfWeek.THURSDAY, 11, 30, 12, 20, "B-102", subjects.get("CSE 3219"), null); // (EK)
        add(seeded, room, secA, DayOfWeek.THURSDAY, 12, 20, 13, 10, "B-102", subjects.get("CSE 3211"), null);
        add(seeded, room, secA, DayOfWeek.THURSDAY, 14, 30, 17, 0, "CSE-306/501", subjects.get("CSE 3230"), null);

        // SEC - B (KUET CSE 3rd Year 2nd Term)
        add(seeded, room, secB, DayOfWeek.SUNDAY, 8, 0, 10, 30, "CSE-103", subjects.get("CSE 3218"), null);
        add(seeded, room, secB, DayOfWeek.SUNDAY, 10, 40, 11, 30, "B-502", subjects.get("CSE 3217"), null);
        add(seeded, room, secB, DayOfWeek.SUNDAY, 11, 30, 12, 20, "B-502", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secB, DayOfWeek.SUNDAY, 12, 20, 13, 10, "B-502", subjects.get("CSE 3211"), null);
        add(seeded, room, secB, DayOfWeek.SUNDAY, 14, 30, 17, 0, "CSE-103", subjects.get("CSE 3220"), shawonSir);

        add(seeded, room, secB, DayOfWeek.MONDAY, 9, 40, 10, 30, "B-306", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secB, DayOfWeek.MONDAY, 10, 40, 11, 30, "B-306", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secB, DayOfWeek.MONDAY, 11, 30, 12, 20, "B-306", subjects.get("CSE 3217"), null);
        add(seeded, room, secB, DayOfWeek.MONDAY, 14, 30, 17, 0, "CSE-305", subjects.get("CSE 3210"), waliulSir);

        add(seeded, room, secB, DayOfWeek.TUESDAY, 8, 0, 8, 50, "B-306", subjects.get("CSE 3209"), null); // (TR)
        add(seeded, room, secB, DayOfWeek.TUESDAY, 8, 50, 9, 40, "B-306", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secB, DayOfWeek.TUESDAY, 9, 40, 10, 30, "B-306", subjects.get("HUM 3247"), null);
        add(seeded, room, secB, DayOfWeek.TUESDAY, 10, 40, 13, 10, "B-306", subjects.get("CSE 3200"), null);
        add(seeded, room, secB, DayOfWeek.TUESDAY, 14, 30, 17, 0, "CSE-103", subjects.get("CSE 3212"), null);

        add(seeded, room, secB, DayOfWeek.WEDNESDAY, 10, 40, 13, 10, "CSE-305", subjects.get("CSE 3210"), waliulSir);
        add(seeded, room, secB, DayOfWeek.WEDNESDAY, 14, 30, 15, 20, "B-502", subjects.get("CSE 3211"), null);
        add(seeded, room, secB, DayOfWeek.WEDNESDAY, 15, 20, 16, 10, "B-502", subjects.get("HUM 3247"), null);

        add(seeded, room, secB, DayOfWeek.THURSDAY, 8, 50, 9, 40, "B-306", subjects.get("CSE 3217"), null);
        add(seeded, room, secB, DayOfWeek.THURSDAY, 9, 40, 10, 30, "B-306", subjects.get("CSE 3211"), null);
        add(seeded, room, secB, DayOfWeek.THURSDAY, 10, 40, 11, 30, "B-306", subjects.get("CSE 3219"), null); // (EK)
        add(seeded, room, secB, DayOfWeek.THURSDAY, 11, 30, 12, 20, "B-306", subjects.get("HUM 3247"), null);
        add(seeded, room, secB, DayOfWeek.THURSDAY, 14, 30, 17, 0, "CSE-306/501", subjects.get("CSE 3230"), null);

        return slots.saveAll(seeded);
    }

    private void seedRoutineExceptions(Classroom room, List<RoutineSlot> roomSlots, User shawonSir) {
        LocalDate today = LocalDate.now(DHAKA);
        LocalDate nextMon = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        LocalDate nextThu = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.THURSDAY));

        roomSlots.stream()
                .filter(s -> s.getDay() == DayOfWeek.MONDAY && s.getSubject() != null
                        && "CSE 3220".equalsIgnoreCase(s.getSubject().getCode()))
                .findFirst()
                .ifPresent(slot -> {
                    if (routineExceptions.findBySlotIdAndExceptionDate(slot.getId(), nextMon).isEmpty()) {
                        routineExceptions.save(new RoutineException(
                                room, slot.getSection(), slot, nextMon,
                                RoutineExceptionType.RESCHEDULED,
                                LocalTime.of(14, 30), LocalTime.of(17, 0),
                                "CSE-306", shawonSir,
                                "Moved to seminar room CSE-306 for Sprint-3 project demo"));
                    }
                });

        roomSlots.stream()
                .filter(s -> s.getDay() == DayOfWeek.THURSDAY && s.getSubject() != null
                        && "HUM 3247".equalsIgnoreCase(s.getSubject().getCode()))
                .findFirst()
                .ifPresent(slot -> {
                    if (routineExceptions.findBySlotIdAndExceptionDate(slot.getId(), nextThu).isEmpty()) {
                        routineExceptions.save(new RoutineException(
                                room, slot.getSection(), slot, nextThu,
                                RoutineExceptionType.CANCELLED,
                                null, null, null, null,
                                "Departmental seminar — makeup slot will be announced on notice board"));
                    }
                });
    }

    private List<Notice> seedClassroomNotices(
            Classroom room, ClassSection secA, ClassSection secB,
            User cr, User cr2, User waliulSir, User nabilSir, User shawonSir,
            Map<String, Subject> subjects) {
        Map<String, Notice> byTitle = new java.util.LinkedHashMap<>();
        for (Notice n : notices.findByClassroomIdOrderByPinnedDescIdDesc(room.getId())) {
            byTitle.putIfAbsent(n.getTitle().trim().toLowerCase(java.util.Locale.ROOT), n);
        }
        List<Notice> result = new ArrayList<>();
        result.add(ensureNotice(byTitle, room, cr,
                "CT-2 Schedule: CSE 3209 Artificial Intelligence",
                "Class Test 2 covers informed search (A*, IDA*), adversarial search (Alpha-Beta), and CSPs. Held on Tuesday at 10:40 AM in B-306 (SEC - A) and 08:00 AM in B-306 (SEC - B).",
                true, List.of(secA, secB), List.of(subjects.get("CSE 3209"))));
        result.add(ensureNotice(byTitle, room, shawonSir,
                "CSE 3220 Final Project Demo & Viva Schedule",
                "Each 3-member group gets 15 minutes (10-min live walkthrough + 5-min Q&A) in CSE-103. Make sure CI is green, Docker Compose builds cleanly, and demo credentials are tested beforehand.",
                true, List.of(secA, secB), List.of(subjects.get("CSE 3220"))));
        result.add(ensureNotice(byTitle, room, nabilSir,
                "Software Engineering Case Study Rubric & Pattern Guidelines",
                "Document at least 6 GoF/architectural patterns with concrete class references, sequence diagrams, and trade-off analysis in your SRS report.",
                false, List.of(secA, secB), List.of(subjects.get("CSE 3219"))));
        result.add(ensureNotice(byTitle, room, waliulSir,
                "AI Lab Workstation Allocation & Notebook Rules (SEC - A)",
                "SEC - A groups 1–8 are assigned workstations WS-01 to WS-16 in CSE-305. Push your reproducible Jupyter notebooks before Sunday 8:00 AM.",
                false, List.of(secA), List.of(subjects.get("CSE 3210"))));
        result.add(ensureNotice(byTitle, room, cr2,
                "Mobile Computing Lab Room & Emulator Setup (SEC - B)",
                "SEC - B students should install Android SDK API 34 and bring USB cables for Sunday morning CSE 3218 lab in CSE-103.",
                false, List.of(secB), List.of(subjects.get("CSE 3217"), subjects.get("CSE 3218"))));
        result.add(ensureNotice(byTitle, room, cr,
                "Mid-Term Attendance Summary & Seminar Abstract Reminder",
                "Attendance sheets up to Week 8 have been verified. Please submit your CSE 3230 technical seminar abstract before next Thursday afternoon.",
                false, List.of(), List.of(subjects.get("CSE 3230"))));
        return result;
    }

    private List<Assignment> seedClassroomAssignmentsAndDiscussions(
            Classroom room, ClassSection secA, ClassSection secB,
            User cr, User cr2, User waliulSir, User nabilSir, User shawonSir,
            User student1, User alif, User sulaiman, User rusho,
            Map<String, Subject> subjects, Instant now) {
        Map<String, Assignment> byTitle = new java.util.LinkedHashMap<>();
        for (Assignment a : assignments.findByClassroomIdOrderByIdDesc(room.getId())) {
            byTitle.putIfAbsent(a.getTitle().trim().toLowerCase(java.util.Locale.ROOT), a);
        }

        Assignment asg1 = ensureAssignment(byTitle, room, waliulSir,
                "A* Search & Minimax Game Tree Lab",
                "Implement A* with Manhattan & Euclidean heuristics plus Alpha-Beta pruning on a 6x6 board. Include runtime benchmarks and state-space plots.",
                now.plus(2, ChronoUnit.DAYS),
                "https://demo.classsync.kuet.edu/assignments/cse3209-astar-minimax",
                AssignmentStatus.PUBLISHED,
                List.of(secA, secB),
                List.of(subjects.get("CSE 3209"), subjects.get("CSE 3210")));

        Assignment asg2 = ensureAssignment(byTitle, room, shawonSir,
                "CSE 3220 Sprint-3 Architecture & CI Verification",
                "Deliver full REST + WebSocket demo, green Maven test suite, Docker Compose health check, and live deployment verification notes.",
                now.plus(4, ChronoUnit.DAYS),
                "https://demo.classsync.kuet.edu/assignments/cse3220-sprint3-demo",
                AssignmentStatus.PUBLISHED,
                List.of(),
                List.of(subjects.get("CSE 3220")));

        Assignment asg3 = ensureAssignment(byTitle, room, nabilSir,
                "SRS & Design Patterns Case Study Report",
                "Prepare a structured IEEE-style SRS and map every implemented design pattern to its exact package, interfaces, and test cases.",
                now.plus(6, ChronoUnit.DAYS),
                "https://demo.classsync.kuet.edu/assignments/cse3219-srs-patterns",
                AssignmentStatus.PUBLISHED,
                List.of(secA, secB),
                List.of(subjects.get("CSE 3219")));

        Assignment asg4 = ensureAssignment(byTitle, room, cr2,
                "Mobile Computing Wireless Handover Notes",
                "Compile a 2-page comparative summary of hard vs soft handover and 5G NR mobility procedures for class review.",
                now.plus(9, ChronoUnit.DAYS),
                "https://demo.classsync.kuet.edu/assignments/cse3217-handover-notes",
                AssignmentStatus.PUBLISHED,
                List.of(),
                List.of(subjects.get("CSE 3217")));

        Assignment asg5 = ensureAssignment(byTitle, room, waliulSir,
                "Prolog Knowledge Base & Resolution Lab (SEC - A)",
                "Encode a university prerequisite solver in SWI-Prolog and demonstrate unification traces for recursive queries.",
                now.plus(12, ChronoUnit.DAYS),
                "https://demo.classsync.kuet.edu/assignments/cse3210-prolog-lab",
                AssignmentStatus.PUBLISHED,
                List.of(secA),
                List.of(subjects.get("CSE 3210")));

        Assignment asg6Closed = ensureAssignment(byTitle, room, nabilSir,
                "Lab 1: Git Branching & PR Code Review Exercise",
                "Completed Week-3 warmup: feature branches, PR review comments, squash merge, and CI checks.",
                now.minus(5, ChronoUnit.DAYS),
                "https://demo.classsync.kuet.edu/assignments/cse3219-git-lab1",
                AssignmentStatus.CLOSED,
                List.of(),
                List.of(subjects.get("CSE 3219")));

        Assignment asg7Draft = ensureAssignment(byTitle, room, shawonSir,
                "Final Deployment & Observability Checklist (Draft)",
                "Instructor draft ready to publish during final viva week — covers Grafana panels, Prometheus alerts, and backup steps.",
                now.plus(15, ChronoUnit.DAYS),
                "https://demo.classsync.kuet.edu/assignments/cse3220-final-checklist",
                AssignmentStatus.DRAFT,
                List.of(),
                List.of(subjects.get("CSE 3220")));

        Assignment asg8Draft = ensureAssignment(byTitle, room, waliulSir,
                "Bayesian Networks Bonus Problem Set (Draft)",
                "Optional bonus exercises on variable elimination and conditional independence for SEC - B.",
                now.plus(18, ChronoUnit.DAYS),
                "https://demo.classsync.kuet.edu/assignments/cse3209-bayes-bonus",
                AssignmentStatus.DRAFT,
                List.of(secB),
                List.of(subjects.get("CSE 3209")));

        // Diverse completions so every student and both CRs have Completed and Not Completed items
        ensureSubmission(asg1, alif, now.minus(18, ChronoUnit.HOURS));
        ensureSubmission(asg1, student1, now.minus(12, ChronoUnit.HOURS));
        ensureSubmission(asg1, cr2, now.minus(11, ChronoUnit.HOURS));
        ensureSubmission(asg2, sulaiman, now.minus(20, ChronoUnit.HOURS));
        ensureSubmission(asg2, student1, now.minus(10, ChronoUnit.HOURS));
        ensureSubmission(asg3, rusho, now.minus(16, ChronoUnit.HOURS));
        ensureSubmission(asg4, cr, now.minus(8, ChronoUnit.HOURS));
        ensureSubmission(asg6Closed, alif, now.minus(6, ChronoUnit.DAYS));
        ensureSubmission(asg6Closed, sulaiman, now.minus(6, ChronoUnit.DAYS));
        ensureSubmission(asg6Closed, rusho, now.minus(6, ChronoUnit.DAYS));
        ensureSubmission(asg6Closed, student1, now.minus(6, ChronoUnit.DAYS));
        ensureSubmission(asg6Closed, cr, now.minus(6, ChronoUnit.DAYS));
        ensureSubmission(asg6Closed, cr2, now.minus(6, ChronoUnit.DAYS));

        // Threaded public & private discussions (seeded once per assignment)
        if (comments.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(room.getId(), asg1.getId()).isEmpty()) {
            Comment c1 = comments.save(new Comment(room, asg1, null, alif,
                    "Sir, should our A* benchmark compare expanded nodes across random 8-puzzle and 15-puzzle boards?",
                    CommentVisibility.PUBLIC, List.of()));
            comments.save(new Comment(room, asg1, c1, waliulSir,
                    "Yes, include at least 20 random solvable boards and report both mean expanded nodes and runtime in ms.",
                    CommentVisibility.PUBLIC, List.of()));

            Comment c1Priv = comments.save(new Comment(room, asg1, null, sulaiman,
                    "Sir, I had a brief medical leave on Monday — may I submit the SEC - B benchmark table 12 hours after the lab?",
                    CommentVisibility.PRIVATE, List.of(sulaiman, waliulSir)));
            comments.save(new Comment(room, asg1, c1Priv, waliulSir,
                    "Approved, Sulaiman. Submit by tomorrow evening and attach your lab partner's roll number in the header.",
                    CommentVisibility.PRIVATE, List.of(sulaiman, waliulSir)));
        }

        if (comments.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(room.getId(), asg2.getId()).isEmpty()) {
            Comment c2 = comments.save(new Comment(room, asg2, null, cr,
                    "Reminder: push your latest commits before Monday 2:00 PM so Shawon Sir can review the CI run live.",
                    CommentVisibility.PUBLIC, List.of()));
            comments.save(new Comment(room, asg2, c2, rusho,
                    "Thanks! Our Docker Compose build and integration tests are all passing on the demo branch.",
                    CommentVisibility.PUBLIC, List.of()));

            Comment c2PrivRusho = comments.save(new Comment(room, asg2, null, rusho,
                    "Sir, can our group demonstrate the Google Drive OAuth flow alongside local fallback during the 15-minute slot?",
                    CommentVisibility.PRIVATE, List.of(rusho, shawonSir)));
            comments.save(new Comment(room, asg2, c2PrivRusho, shawonSir,
                    "Yes, Rusho — keep the storage walkthrough to 2 minutes so you still have time for AI assistant and chat.",
                    CommentVisibility.PRIVATE, List.of(rusho, shawonSir)));

            comments.save(new Comment(room, asg2, null, alif,
                    "Sir, we added Prometheus metrics in our compose stack — should we include screenshots in the sprint report?",
                    CommentVisibility.PRIVATE, List.of(alif, shawonSir)));
        }

        if (comments.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(room.getId(), asg3.getId()).isEmpty()) {
            comments.save(new Comment(room, asg3, null, student1,
                    "Should sequence diagrams cover both the WebSocket chat flow and the AI confirmation workflow?",
                    CommentVisibility.PUBLIC, List.of()));
            Comment c3PrivAlif = comments.save(new Comment(room, asg3, null, alif,
                    "Sir, would you like our SRS Appendix to include the full OpenAPI endpoint table or just the core endpoints?",
                    CommentVisibility.PRIVATE, List.of(alif, nabilSir)));
            comments.save(new Comment(room, asg3, c3PrivAlif, nabilSir,
                    "Include the core grouped endpoint table and link to the full API.md in your GitHub repository.",
                    CommentVisibility.PRIVATE, List.of(alif, nabilSir)));
        }

        return List.of(asg1, asg2, asg3, asg4, asg5, asg6Closed, asg7Draft, asg8Draft);
    }

    private List<ClassForm> seedClassroomForms(
            Classroom room, ClassSection secA, ClassSection secB,
            User cr, User cr2, User waliulSir, User nabilSir, User shawonSir,
            User student1, User alif, User sulaiman, User rusho,
            Map<String, Subject> subjects, Instant now) {
        Map<String, ClassForm> byTitle = new java.util.LinkedHashMap<>();
        for (ClassForm f : forms.findByClassroomIdOrderByIdDesc(room.getId())) {
            byTitle.putIfAbsent(f.getTitle().trim().toLowerCase(java.util.Locale.ROOT), f);
        }

        ClassForm f1 = ensureForm(byTitle, room, cr,
                "CSE 3220 Final Presentation Slot Registration",
                "Pick your 3-member group's preferred 15-minute live presentation slot for next week.",
                "https://forms.demo.classsync.kuet.edu/cse3220-presentation-slots",
                now.plus(3, ChronoUnit.DAYS),
                List.of(), List.of(subjects.get("CSE 3220")));

        ClassForm f2 = ensureForm(byTitle, room, waliulSir,
                "AI Lab Dataset & Partner Selection Form",
                "Register your 2-person lab pair and preferred dataset for the CSE 3210 mini-project.",
                "https://forms.demo.classsync.kuet.edu/cse3210-dataset-selection",
                now.plus(5, ChronoUnit.DAYS),
                List.of(secA, secB), List.of(subjects.get("CSE 3210")));

        ClassForm f3 = ensureForm(byTitle, room, nabilSir,
                "Mid-Term Course Feedback & Revision Topics",
                "Share which software engineering topics you want covered in the pre-final revision lecture.",
                "https://forms.demo.classsync.kuet.edu/cse3219-midterm-feedback",
                now.plus(7, ChronoUnit.DAYS),
                List.of(), List.of(subjects.get("CSE 3219")));

        ClassForm f4 = ensureForm(byTitle, room, shawonSir,
                "SEC - B Lab Makeup Attendance Confirmation",
                "Confirm attendance if your team needs the extra Thursday makeup lab session in CSE-103.",
                "https://forms.demo.classsync.kuet.edu/cse3220-secb-makeup",
                now.plus(11, ChronoUnit.DAYS),
                List.of(secB), List.of(subjects.get("CSE 3220")));

        ClassForm f5 = ensureForm(byTitle, room, cr2,
                "Industrial Tour & Technical Seminar Registration",
                "Enter your student roll, emergency contact, and T-shirt size for the 3-2 departmental seminar.",
                "https://forms.demo.classsync.kuet.edu/cse3230-seminar-registration",
                now.plus(14, ChronoUnit.DAYS),
                List.of(), List.of(subjects.get("CSE 3230")));

        ensureFormResponse(f1, alif, now.minus(24, ChronoUnit.HOURS));
        ensureFormResponse(f1, sulaiman, now.minus(20, ChronoUnit.HOURS));
        ensureFormResponse(f1, student1, now.minus(15, ChronoUnit.HOURS));
        ensureFormResponse(f1, cr2, now.minus(14, ChronoUnit.HOURS));
        ensureFormResponse(f2, sulaiman, now.minus(18, ChronoUnit.HOURS));
        ensureFormResponse(f2, rusho, now.minus(12, ChronoUnit.HOURS));
        ensureFormResponse(f2, cr, now.minus(9, ChronoUnit.HOURS));
        ensureFormResponse(f3, alif, now.minus(10, ChronoUnit.HOURS));
        ensureFormResponse(f3, cr2, now.minus(8, ChronoUnit.HOURS));
        ensureFormResponse(f4, rusho, now.minus(6, ChronoUnit.HOURS));
        ensureFormResponse(f5, cr, now.minus(4, ChronoUnit.HOURS));

        return List.of(f1, f2, f3, f4, f5);
    }

    private void seedClassroomPolls(
            Classroom room, ClassSection secA, ClassSection secB,
            User cr, User waliulSir, User nabilSir, User shawonSir,
            User student1, User alif, User sulaiman, User rusho,
            Map<String, Subject> subjects, Instant now) {
        Map<String, Poll> byQuestion = new java.util.LinkedHashMap<>();
        for (Poll p : polls.findByClassroomIdOrderByIdDesc(room.getId())) {
            byQuestion.putIfAbsent(p.getQuestion().trim().toLowerCase(java.util.Locale.ROOT), p);
        }

        // 1. Open anonymous poll (after-vote totals) — Alif & Rusho can still vote live
        Poll p1 = ensurePoll(byQuestion, room, cr,
                "Preferred extra review slot for CSE 3209 CT-2?",
                PollIdentityMode.ANONYMOUS, PollResultVisibility.AFTER_VOTE, PollStatus.OPEN,
                List.of(secA, secB), List.of(subjects.get("CSE 3209")),
                List.of("Sunday 4:00 PM (B-306)", "Monday 5:00 PM (Online)", "Wednesday 3:30 PM (B-306)"));
        castVoteIfAbsent(p1, p1.getOptions().get(0), student1, now.minus(14, ChronoUnit.HOURS));
        castVoteIfAbsent(p1, p1.getOptions().get(1), sulaiman, now.minus(10, ChronoUnit.HOURS));

        // 2. Open named poll (after-vote totals) — Rusho can still vote live
        Poll p2 = ensurePoll(byQuestion, room, shawonSir,
                "Which hosting stack is your CSE 3220 project team presenting on?",
                PollIdentityMode.NAMED, PollResultVisibility.AFTER_VOTE, PollStatus.OPEN,
                List.of(), List.of(subjects.get("CSE 3220")),
                List.of("Render + Docker", "Railway + Docker", "Local Docker Compose"));
        castVoteIfAbsent(p2, p2.getOptions().get(0), alif, now.minus(12, ChronoUnit.HOURS));
        castVoteIfAbsent(p2, p2.getOptions().get(0), sulaiman, now.minus(11, ChronoUnit.HOURS));
        castVoteIfAbsent(p2, p2.getOptions().get(1), student1, now.minus(9, ChronoUnit.HOURS));

        // 3. Open anonymous poll (results hidden until closed)
        Poll p3 = ensurePoll(byQuestion, room, nabilSir,
                "Should CT-3 include short design pattern refactoring snippets?",
                PollIdentityMode.ANONYMOUS, PollResultVisibility.AFTER_CLOSE, PollStatus.OPEN,
                List.of(secA, secB), List.of(subjects.get("CSE 3219")),
                List.of("Yes, short Java snippets", "UML diagrams & theory only"));
        castVoteIfAbsent(p3, p3.getOptions().get(0), alif, now.minus(7, ChronoUnit.HOURS));
        castVoteIfAbsent(p3, p3.getOptions().get(1), rusho, now.minus(5, ChronoUnit.HOURS));

        // 4. Closed named poll (shows completed poll history & voter breakdown)
        Poll p4 = ensurePoll(byQuestion, room, waliulSir,
                "Preferred AI Lab final evaluation format?",
                PollIdentityMode.NAMED, PollResultVisibility.AFTER_CLOSE, PollStatus.CLOSED,
                List.of(secA, secB), List.of(subjects.get("CSE 3210")),
                List.of("Live notebook viva", "Timed lab coding test"));
        castVoteIfAbsent(p4, p4.getOptions().get(0), alif, now.minus(4, ChronoUnit.DAYS));
        castVoteIfAbsent(p4, p4.getOptions().get(0), sulaiman, now.minus(4, ChronoUnit.DAYS));
        castVoteIfAbsent(p4, p4.getOptions().get(0), rusho, now.minus(4, ChronoUnit.DAYS));
        castVoteIfAbsent(p4, p4.getOptions().get(1), student1, now.minus(4, ChronoUnit.DAYS));
    }

    private void seedPostReferences(
            Classroom room, User cr, User shawonSir,
            List<Notice> seededNotices, List<Assignment> seededAssignments, List<ClassForm> seededForms) {
        if (!postReferences.findByClassroomIdOrderByIdAsc(room.getId()).isEmpty()
                || seededNotices.size() < 2 || seededAssignments.size() < 2 || seededForms.isEmpty()) {
            return;
        }
        ensureReference(room, FeedItemType.NOTICE, seededNotices.get(0).getId(),
                FeedItemType.ASSIGNMENT, seededAssignments.get(0).getId(), cr);
        ensureReference(room, FeedItemType.NOTICE, seededNotices.get(1).getId(),
                FeedItemType.ASSIGNMENT, seededAssignments.get(1).getId(), shawonSir);
        ensureReference(room, FeedItemType.NOTICE, seededNotices.get(1).getId(),
                FeedItemType.FORM, seededForms.get(0).getId(), shawonSir);
    }

    private void seedClassroomChat(
            Classroom room, User cr, User cr2, User waliulSir, User nabilSir, User shawonSir,
            User student1, User alif, User sulaiman, User rusho) {
        ensureChatMessage(room, cr,
                "Welcome everyone! Week 8 notices, assignments, and updated SEC - A / SEC - B timetables are all live in ClassSync.",
                "demo-chat-1");
        ensureChatMessage(room, cr2,
                "SEC - B students: I posted the Mobile Computing emulator setup notice and seminar registration form.",
                "demo-chat-1b");
        ensureChatMessage(room, waliulSir,
                "For Tuesday's CSE 3209 CT-2, make sure you practice alpha-beta pruning trace trees from the lab guide.",
                "demo-chat-2");
        ensureChatMessage(room, alif,
                "Thanks Sir! I finished the A* benchmark assignment — quick question posted in its discussion thread.",
                "demo-chat-3");
        ensureChatMessage(room, sulaiman,
                "SEC - B folks: don't forget to fill out the AI Lab partner selection form before the deadline.",
                "demo-chat-4");
        ensureChatMessage(room, shawonSir,
                "Monday's SEC - A CSE 3220 lab has been shifted to seminar room CSE-306 for the Sprint-3 live demo.",
                "demo-chat-5");
        ensureChatMessage(room, rusho,
                "Noted Sir! Our team just verified Docker Compose and submitted the SRS case study report.",
                "demo-chat-6");
        ensureChatMessage(room, nabilSir,
                "Great progress teams. Please check the new case study rubric under Notices before finalizing your PDFs.",
                "demo-chat-7");
        ensureChatMessage(room, student1,
                "Voted on the CT-2 review poll — Sunday 4:00 PM works best for SEC - A!",
                "demo-chat-8");
        ensureChatMessage(room, cr,
                "Also remember to vote on Shawon Sir's hosting stack poll and register your presentation slot in Forms.",
                "demo-chat-9");
        ensureChatMessage(room, alif,
                "Just registered our group slot! Good luck everyone for CT-2 and the viva.",
                "demo-chat-10");
    }

    private void seedClassroomNotifications(
            Classroom room, ClassSection secA, ClassSection secB,
            User cr, User waliulSir, User nabilSir, User shawonSir,
            User alif, User sulaiman, User rusho) {
        saveNotificationIfAbsent(room, null, cr, "NOTICE_PUBLISHED",
                "New notice: CT-2 Schedule: CSE 3209 Artificial Intelligence",
                "Class Test 2 will be held on Tuesday in B-306 for both SEC - A and SEC - B.",
                "demo-notif-room-" + room.getId() + "-notice-ct2", null);
        saveNotificationIfAbsent(room, null, shawonSir, "ASSIGNMENT_PUBLISHED",
                "Assignment published: CSE 3220 Sprint-3 Architecture & CI Verification",
                "Deliver full REST + WebSocket demo, green Maven test suite, and deployment verification.",
                "demo-notif-room-" + room.getId() + "-asg-sprint3", null);
        saveNotificationIfAbsent(room, null, cr, "FORM_PUBLISHED",
                "New form: CSE 3220 Final Presentation Slot Registration",
                "Pick your 3-member group's preferred 15-minute presentation window.",
                "demo-notif-room-" + room.getId() + "-form-slots", null);
        saveNotificationIfAbsent(room, secA, shawonSir, "ROUTINE_EXCEPTION",
                "Room change for Monday CSE 3220 Lab (SEC - A)",
                "Moved to seminar room CSE-306 for Sprint-3 project demo.",
                "demo-notif-room-" + room.getId() + "-routine-mon", null);
        saveNotificationIfAbsent(room, secB, nabilSir, "NOTICE_PUBLISHED",
                "SRS & Design Patterns rubric posted",
                "Check the rubric details in Notices and link your GitHub API documentation.",
                "demo-notif-room-" + room.getId() + "-notice-srs", null);
        saveNotificationIfAbsent(room, null, waliulSir, "PRIVATE_COMMENT",
                "Private reply from Waliul Sir",
                "Approved your SEC - B benchmark extension request on A* Search & Minimax Lab.",
                "demo-notif-room-" + room.getId() + "-priv-sulaiman", List.of(sulaiman, waliulSir));
        saveNotificationIfAbsent(room, null, shawonSir, "PRIVATE_COMMENT",
                "Private reply from Md. Nazirul Hasan Shawon Sir",
                "Keep the Google Drive storage walkthrough to 2 minutes during the Sprint-3 demo.",
                "demo-notif-room-" + room.getId() + "-priv-rusho", List.of(rusho, shawonSir));
        saveNotificationIfAbsent(room, null, nabilSir, "PRIVATE_COMMENT",
                "Private reply from Nabil Faiyaz Sadi Sir",
                "Include the core grouped endpoint table in your SRS appendix.",
                "demo-notif-room-" + room.getId() + "-priv-alif", List.of(alif, nabilSir));
    }

    private Notice ensureNotice(
            Map<String, Notice> byTitle, Classroom room, User author, String title, String body, boolean pinned,
            List<ClassSection> secTags, List<Subject> subjTags) {
        String key = title.trim().toLowerCase(java.util.Locale.ROOT);
        Notice existing = byTitle.get(key);
        if (existing != null) {
            return existing;
        }
        Notice n = new Notice(title, body, pinned, author, room);
        n.replaceSections(secTags);
        n.replaceSubjects(subjTags);
        Notice saved = notices.save(n);
        byTitle.put(key, saved);
        return saved;
    }

    private Assignment ensureAssignment(
            Map<String, Assignment> byTitle, Classroom room, User author, String title, String description,
            Instant dueAt, String link, AssignmentStatus status,
            List<ClassSection> secTags, List<Subject> subjTags) {
        String key = title.trim().toLowerCase(java.util.Locale.ROOT);
        Assignment existing = byTitle.get(key);
        if (existing != null) {
            return existing;
        }
        Assignment a = Assignment.builder()
                .classroom(room)
                .title(title)
                .description(description)
                .subject(subjTags.isEmpty() ? null : subjTags.get(0))
                .author(author)
                .dueAt(dueAt)
                .link(link)
                .status(status)
                .build();
        a.replaceSections(secTags);
        a.replaceSubjects(subjTags);
        Assignment saved = assignments.save(a);
        byTitle.put(key, saved);
        return saved;
    }

    private void ensureSubmission(Assignment assignment, User learner, Instant submittedAt) {
        if (!submissions.existsByAssignmentIdAndStudentId(assignment.getId(), learner.getId())) {
            submissions.save(new Submission(assignment, learner, submittedAt));
        }
    }

    private ClassForm ensureForm(
            Map<String, ClassForm> byTitle, Classroom room, User author, String title, String description, String url,
            Instant deadline, List<ClassSection> secTags, List<Subject> subjTags) {
        String key = title.trim().toLowerCase(java.util.Locale.ROOT);
        ClassForm existing = byTitle.get(key);
        if (existing != null) {
            return existing;
        }
        ClassForm f = new ClassForm(room, title, description, url, deadline, author);
        f.replaceSections(secTags);
        f.replaceSubjects(subjTags);
        ClassForm saved = forms.save(f);
        byTitle.put(key, saved);
        return saved;
    }

    private void ensureFormResponse(ClassForm form, User learner, Instant submittedAt) {
        if (!formResponses.existsByFormIdAndStudentId(form.getId(), learner.getId())) {
            formResponses.save(new FormResponse(form, learner, submittedAt));
        }
    }

    private Poll ensurePoll(
            Map<String, Poll> byQuestion, Classroom room, User author, String question,
            PollIdentityMode identityMode, PollResultVisibility visibility, PollStatus status,
            List<ClassSection> secTags, List<Subject> subjTags, List<String> optionLabels) {
        String key = question.trim().toLowerCase(java.util.Locale.ROOT);
        Poll existing = byQuestion.get(key);
        if (existing != null) {
            return existing;
        }
        Poll p = new Poll(room, author, question, identityMode, visibility);
        p.setStatus(status);
        p.replaceSections(secTags);
        p.replaceSubjects(subjTags);
        for (int i = 0; i < optionLabels.size(); i++) {
            p.addOption(new PollOption(p, optionLabels.get(i), i));
        }
        Poll saved = polls.saveAndFlush(p);
        byQuestion.put(key, saved);
        return saved;
    }

    private void castVoteIfAbsent(Poll poll, PollOption option, User voter, Instant votedAt) {
        if (pollVoterRecords.existsByPollIdAndVoterId(poll.getId(), voter.getId())) {
            return;
        }
        pollVoterRecords.save(new PollVoterRecord(poll, voter, votedAt));
        pollBallots.save(new PollBallot(
                poll, option, poll.getIdentityMode() == PollIdentityMode.NAMED ? voter : null));
    }

    private void ensureChatMessage(Classroom room, User sender, String content, String clientMessageId) {
        if (chatMessages.findByClassroomIdAndSenderIdAndClientMessageId(
                room.getId(), sender.getId(), clientMessageId).isEmpty()) {
            chatMessages.save(new ChatMessage(room, sender, content, clientMessageId));
        }
    }

    private void ensureReference(
            Classroom room, FeedItemType srcType, Long srcId, FeedItemType tgtType, Long tgtId, User actor) {
        if (!postReferences.existsByClassroomIdAndSourceTypeAndSourceIdAndTargetTypeAndTargetId(
                room.getId(), srcType, srcId, tgtType, tgtId)) {
            postReferences.save(new PostReference(room, srcType, srcId, tgtType, tgtId, actor));
        }
    }

    private void saveNotificationIfAbsent(
            Classroom room, ClassSection section, User actor, String eventType,
            String title, String message, String dedupeKey, List<User> privateRecipients) {
        if (notifications.findByDedupeKey(dedupeKey).isPresent()) {
            return;
        }
        ClassroomNotification n = new ClassroomNotification(room, section, actor, eventType, title, message, dedupeKey);
        if (privateRecipients != null && !privateRecipients.isEmpty()) {
            n.markPrivateRecipients(privateRecipients);
        }
        notifications.save(n);
    }

    private ClassSection ensureSection(Classroom room, String name) {
        return sections.findByRoomIdOrderById(room.getId()).stream()
                .filter(s -> name.equalsIgnoreCase(s.getName()))
                .findFirst()
                .orElseGet(() -> sections.save(new ClassSection(room, name)));
    }

    private ClassroomMember ensureMember(Classroom room, User user, RoleName role, boolean approved) {
        return members.findByRoomIdAndUserId(room.getId(), user.getId())
                .orElseGet(() -> members.save(new ClassroomMember(room, user, role, approved)));
    }

    private static void assignSection(ClassroomMember member, ClassSection section) {
        if (member.getSection() == null) {
            member.setSection(section);
        }
    }

    private static void add(
            List<RoutineSlot> list,
            Classroom room,
            ClassSection section,
            DayOfWeek day,
            int sh,
            int sm,
            int eh,
            int em,
            String roomNo,
            Subject subject,
            User teacher) {
        list.add(new RoutineSlot(room, section, day, LocalTime.of(sh, sm), LocalTime.of(eh, em), roomNo, subject, teacher));
    }
}
