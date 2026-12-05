package edu.kuet.classsync.classroom.notification;

import java.time.Instant;

public record ClassroomNotificationResponse(
        Long id,
        Long classroomId,
        Long sectionId,
        String sectionName,
        Long actorId,
        String actorName,
        String eventType,
        String title,
        String message,
        Instant createdAt) {
}
