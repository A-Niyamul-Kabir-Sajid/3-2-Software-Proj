package edu.kuet.classsync.classroom.notification;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists, deduplicates, and filters classroom notifications inside the mutating transaction. */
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
        ClassroomNotificationResponse response = toResponse(saved);
        eventPublisher.publishEvent(new ClassroomNotificationCreatedEvent(
                saved.getId(),
                room.getId(),
                section == null ? null : section.getId(),
                saved.getEventType(),
                saved.getTitle(),
                saved.getMessage(),
                false,
                List.of(),
                response));
        return response;
    }

    @Transactional
    public ClassroomNotificationResponse publishPrivateIfAbsent(
            Classroom room,
            User actor,
            Collection<User> recipients,
            String eventType,
            String title,
            String message,
            String dedupeKey) {
        Map<Long, User> distinctRecipients = new LinkedHashMap<>();
        if (recipients != null) {
            for (User u : recipients) {
                if (u != null && u.getId() != null) {
                    distinctRecipients.put(u.getId(), u);
                }
            }
        }
        if (distinctRecipients.isEmpty()) {
            return null;
        }
        var existing = repository.findByDedupeKey(dedupeKey);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }
        ClassroomNotification entity = new ClassroomNotification(
                room, null, actor, eventType, title, message, dedupeKey);
        entity.markPrivateRecipients(distinctRecipients.values());
        ClassroomNotification saved = repository.saveAndFlush(entity);
        ClassroomNotificationResponse response = toResponse(saved);
        List<String> emails = distinctRecipients.values().stream()
                .map(User::getEmail)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        eventPublisher.publishEvent(new ClassroomNotificationCreatedEvent(
                saved.getId(),
                room.getId(),
                null,
                saved.getEventType(),
                saved.getTitle(),
                saved.getMessage(),
                true,
                emails,
                response));
        return response;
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
        return listForMember(roomId, null);
    }

    @Transactional(readOnly = true)
    public List<ClassroomNotificationResponse> listForMember(Long roomId, Long afterId) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        boolean isStaff = viewer.getRole() == RoleName.CR || viewer.getRole() == RoleName.TEACHER;
        Long viewerId = viewer.getUser().getId();
        Long selectedSectionId = viewer.getSection() == null ? null : viewer.getSection().getId();
        List<ClassroomNotification> source = afterId != null
                ? repository.findByClassroomIdAndIdGreaterThanOrderByIdAsc(roomId, afterId)
                : repository.findByClassroomIdOrderByCreatedAtDescIdDesc(roomId);
        return source.stream()
                .filter(n -> isVisibleToMember(n, viewerId, isStaff, selectedSectionId))
                .map(ClassroomNotificationService::toResponse)
                .toList();
    }

    private static boolean isVisibleToMember(
            ClassroomNotification n, Long viewerId, boolean isStaff, Long selectedSectionId) {
        if (n.isPrivateTargeted()) {
            return n.getRecipients().stream().anyMatch(u -> Objects.equals(u.getId(), viewerId));
        }
        return isStaff
                || selectedSectionId == null
                || n.getSection() == null
                || Objects.equals(n.getSection().getId(), selectedSectionId);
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
