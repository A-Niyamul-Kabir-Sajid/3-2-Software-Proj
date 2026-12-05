package edu.kuet.classsync.classroom.notification;

/** Post-commit domain event emitted when a new durable classroom notification is persisted. */
public record ClassroomNotificationCreatedEvent(
        Long notificationId,
        Long classroomId,
        Long sectionId,
        String eventType,
        String title,
        String message) {
}
