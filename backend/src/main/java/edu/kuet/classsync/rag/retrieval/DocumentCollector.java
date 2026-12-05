package edu.kuet.classsync.rag.retrieval;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.rag.retrieval.Document.SourceType;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Collects current class content on demand rather than maintaining a stale secondary index. */
@Service
public class DocumentCollector {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final NoticeRepository noticeRepository;
    private final AssignmentRepository assignmentRepository;
    private final RoutineSlotRepository routineSlotRepository;

    public DocumentCollector(NoticeRepository noticeRepository, AssignmentRepository assignmentRepository,
                             RoutineSlotRepository routineSlotRepository) {
        this.noticeRepository = noticeRepository;
        this.assignmentRepository = assignmentRepository;
        this.routineSlotRepository = routineSlotRepository;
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

    private static Document assignmentDocument(Assignment assignment) {
        String subject = assignment.getSubject().getCode() + " " + assignment.getSubject().getTitle();
        String due = assignment.getDueAt() == null ? "No due date" : assignment.getDueAt().toString();
        String text = String.join(". ", List.of(
                subject,
                "Due: " + due,
                normalize(assignment.getDescription()),
                normalize(assignment.getLink())));
        return new Document(SourceType.ASSIGNMENT, assignment.getId(), assignment.getTitle(), text);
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
