package edu.kuet.classsync.classroom.notification;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists and deduplicates classroom notifications inside the mutating transaction. */
@Service
public class ClassroomNotificationService {

    private final ClassroomService classrooms;
    private final ClassroomNotificationRepository repository;
    private final ApplicationEventPublisher eventPublisher;

    public ClassroomNotificationService(
            ClassroomService classrooms,
            ClassroomNotificationRepository repository,
            ApplicationEventPublisher eventPublisher) {
        this.classrooms = classrooms;
        this.repository = repository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ClassroomNotificationResponse publishIfAbsent(
            Classroom room,
            ClassSection section,
            User actor,
            String eventType,
            String title,
            String message,
            String dedupeKey) {
        var existing = repository.findByDedupeKey(dedupeKey);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }
        ClassroomNotification saved = repository.saveAndFlush(new ClassroomNotification(
                room, section, actor, eventType, title, message, dedupeKey));
        eventPublisher.publishEvent(new ClassroomNotificationCreatedEvent(
                saved.getId(),
                room.getId(),
                section == null ? null : section.getId(),
                saved.getEventType(),
                saved.getTitle(),
                saved.getMessage()));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ClassroomNotificationResponse findByDedupeKey(String dedupeKey) {
        if (dedupeKey == null) {
            return null;
        }
        return repository.findByDedupeKey(dedupeKey).map(ClassroomNotificationService::toResponse).orElse(null);
    }

    @Transactional(readOnly = true)
    public List<ClassroomNotificationResponse> listForMember(Long roomId) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        boolean isStaff = viewer.getRole() == RoleName.CR || viewer.getRole() == RoleName.TEACHER;
        Long selectedSectionId = viewer.getSection() == null ? null : viewer.getSection().getId();
        return repository.findByClassroomIdOrderByCreatedAtDescIdDesc(roomId).stream()
                .filter(n -> isStaff
                        || selectedSectionId == null
                        || n.getSection() == null
                        || Objects.equals(n.getSection().getId(), selectedSectionId))
                .map(ClassroomNotificationService::toResponse)
                .toList();
    }

    public static ClassroomNotificationResponse toResponse(ClassroomNotification n) {
        return new ClassroomNotificationResponse(
                n.getId(),
                n.getClassroom().getId(),
                n.getSection() == null ? null : n.getSection().getId(),
                n.getSection() == null ? null : n.getSection().getName(),
                n.getActor().getId(),
                n.getActor().getName(),
                n.getEventType(),
                n.getTitle(),
                n.getMessage(),
                n.getCreatedAt());
    }
}
