package edu.kuet.classsync.rag.retrieval;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.classroom.feed.TagFormatter;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.poll.Poll;
import edu.kuet.classsync.poll.PollOption;
import edu.kuet.classsync.poll.PollRepository;
import edu.kuet.classsync.poll.PollStatus;
import edu.kuet.classsync.rag.retrieval.Document.SourceType;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.user.entity.User;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Collects current class content on demand rather than maintaining a stale secondary index. */
@Service
public class DocumentCollector {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DUE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.of("Asia/Dhaka"));

    private final NoticeRepository noticeRepository;
    private final AssignmentRepository assignmentRepository;
    private final RoutineSlotRepository routineSlotRepository;
    private final ClassFormRepository formRepository;
    private final PollRepository pollRepository;

    public DocumentCollector(
            NoticeRepository noticeRepository,
            AssignmentRepository assignmentRepository,
            RoutineSlotRepository routineSlotRepository,
            ClassFormRepository formRepository,
            PollRepository pollRepository) {
        this.noticeRepository = noticeRepository;
        this.assignmentRepository = assignmentRepository;
        this.routineSlotRepository = routineSlotRepository;
        this.formRepository = formRepository;
        this.pollRepository = pollRepository;
    }

    @Transactional(readOnly = true)
    public List<Document> collect() {
        List<Document> documents = new ArrayList<>();
        for (Notice notice : noticeRepository.findByClassroomIsNull()) {
            documents.add(new Document(SourceType.NOTICE, notice.getId(), notice.getTitle(),
                    normalize(notice.getBody())));
        }
        for (Assignment assignment : assignmentRepository.findAllByStatus(AssignmentStatus.PUBLISHED)) {
            documents.add(assignmentDocument(assignment));
        }
        documents.addAll(routineDocuments(routineSlotRepository.findAllByOrderByDayAscStartTimeAsc()));
        return List.copyOf(documents);
    }

    /**
     * Collects classroom-scoped documents visible to {@code viewer}.
     * Never indexes comments (preserving E13 private discussion boundaries) or another teacher's drafts.
     */
    @Transactional(readOnly = true)
    public List<Document> collectForClassroom(Long roomId, User viewer) {
        List<Document> documents = new ArrayList<>();
        for (Notice notice : noticeRepository.findByClassroomIdOrderByPinnedDescIdDesc(roomId)) {
            if (!notice.isArchived()) {
                String tags = TagFormatter.format(notice.getSections(), notice.getSubjects());
                String text = joinNonBlank(
                        normalize(notice.getBody()),
                        tags.isBlank() ? "" : "Tags: " + tags);
                documents.add(new Document(SourceType.NOTICE, notice.getId(), notice.getTitle(), text));
            }
        }
        for (Assignment assignment : assignmentRepository.findByClassroomIdOrderByIdDesc(roomId)) {
            boolean published = assignment.getStatus() == AssignmentStatus.PUBLISHED;
            boolean ownDraft = assignment.getStatus() == AssignmentStatus.DRAFT
                    && viewer != null
                    && Objects.equals(assignment.getAuthor().getId(), viewer.getId());
            if (published || ownDraft) {
                documents.add(classroomAssignmentDocument(assignment));
            }
        }
        for (ClassForm form : formRepository.findByClassroomIdOrderByIdDesc(roomId)) {
            if (!form.isArchived()) {
                String deadline = form.getDeadline() == null ? "No deadline" : formatInstant(form.getDeadline());
                String tags = TagFormatter.format(form.getSections(), form.getSubjects());
                String text = joinNonBlank(
                        "Form deadline: " + deadline,
                        tags.isBlank() ? "" : "Tags: " + tags,
                        normalize(form.getDescription()),
                        normalize(form.getUrl()));
                documents.add(new Document(SourceType.NOTICE, form.getId(), "Form: " + form.getTitle(), text));
            }
        }
        for (Poll poll : pollRepository.findByClassroomIdOrderByIdDesc(roomId)) {
            if (poll.getStatus() != PollStatus.ARCHIVED) {
                String opts = poll.getOptions().stream()
                        .map(PollOption::getLabel)
                        .collect(Collectors.joining(", "));
                String tags = TagFormatter.format(poll.getSections(), poll.getSubjects());
                String text = joinNonBlank(
                        "Poll status: " + poll.getStatus(),
                        opts.isBlank() ? "" : "Options: " + opts,
                        tags.isBlank() ? "" : "Tags: " + tags);
                documents.add(new Document(SourceType.NOTICE, poll.getId(), "Poll: " + poll.getQuestion(), text));
            }
        }
        documents.addAll(classroomRoutineDocuments(routineSlotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(roomId)));
        return List.copyOf(documents);
    }

    private static Document classroomAssignmentDocument(Assignment assignment) {
        String subjects = !assignment.getSubjects().isEmpty()
                ? assignment.getSubjects().stream().map(s -> s.getCode() + " " + s.getTitle()).collect(Collectors.joining(", "))
                : (assignment.getSubject() == null ? ""
                        : assignment.getSubject().getCode() + " " + assignment.getSubject().getTitle());
        String sections = assignment.getSections().isEmpty()
                ? "All sections"
                : assignment.getSections().stream().map(s -> s.getName()).collect(Collectors.joining(", "));
        String due = assignment.getDueAt() == null ? "No due date" : formatInstant(assignment.getDueAt());
        String text = joinNonBlank(
                subjects.isBlank() ? "General assignment" : subjects,
                "Sections: " + sections,
                "Due: " + due,
                normalize(assignment.getDescription()),
                normalize(assignment.getLink()));
        return new Document(SourceType.ASSIGNMENT, assignment.getId(), assignment.getTitle(), text);
    }

    private static Document assignmentDocument(Assignment assignment) {
        String subject = assignment.getSubject() == null
                ? "General"
                : assignment.getSubject().getCode() + " " + assignment.getSubject().getTitle();
        String due = assignment.getDueAt() == null ? "No due date" : formatInstant(assignment.getDueAt());
        String text = joinNonBlank(
                subject,
                "Due: " + due,
                normalize(assignment.getDescription()),
                normalize(assignment.getLink()));
        return new Document(SourceType.ASSIGNMENT, assignment.getId(), assignment.getTitle(), text);
    }

    private static String formatInstant(Instant instant) {
        return DUE_FMT.format(instant) + " (Asia/Dhaka)";
    }

    private static String joinNonBlank(String... parts) {
        return java.util.Arrays.stream(parts)
                .filter(p -> p != null && !p.isBlank())
                .collect(Collectors.joining(". "));
    }

    private static List<Document> classroomRoutineDocuments(List<RoutineSlot> slots) {
        Map<String, List<RoutineSlot>> bySectionAndDay = new LinkedHashMap<>();
        for (RoutineSlot slot : slots) {
            String sectionName = slot.getSection() == null ? "General" : slot.getSection().getName();
            String key = sectionName + " " + slot.getDay();
            bySectionAndDay.computeIfAbsent(key, ignored -> new ArrayList<>()).add(slot);
        }
        return bySectionAndDay.entrySet().stream()
                .map(entry -> {
                    String text = entry.getValue().stream()
                            .map(slot -> slot.getStartTime().format(TIME) + "-" + slot.getEndTime().format(TIME)
                                    + " " + slot.getSubject().getCode() + " " + slot.getSubject().getTitle()
                                    + ", room " + slot.getRoom()
                                    + (slot.getTeacher() == null ? "" : ", teacher " + slot.getTeacher().getName()))
                            .collect(Collectors.joining("; "));
                    return new Document(SourceType.ROUTINE, null, entry.getKey() + " routine", text);
                })
                .toList();
    }

    private static List<Document> routineDocuments(List<RoutineSlot> slots) {
        Map<DayOfWeek, List<RoutineSlot>> byDay = new EnumMap<>(DayOfWeek.class);
        for (RoutineSlot slot : slots) {
            byDay.computeIfAbsent(slot.getDay(), ignored -> new ArrayList<>()).add(slot);
        }
        return byDay.entrySet().stream()
                .map(entry -> {
                    DayOfWeek day = entry.getKey();
                    String text = entry.getValue().stream()
                            .map(slot -> slot.getStartTime().format(TIME) + "-" + slot.getEndTime().format(TIME)
                                    + " " + slot.getSubject().getCode() + " " + slot.getSubject().getTitle()
                                    + ", room " + slot.getRoom()
                                    + (slot.getTeacher() == null ? "" : ", teacher " + slot.getTeacher().getName()))
                            .collect(Collectors.joining("; "));
                    return new Document(SourceType.ROUTINE, null, day + " routine", text);
                })
                .toList();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.replaceAll("\\s+", " ").trim();
    }
}
