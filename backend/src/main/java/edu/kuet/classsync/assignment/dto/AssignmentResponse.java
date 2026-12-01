package edu.kuet.classsync.assignment.dto;

import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import java.time.Instant;

/** Public representation of an assignment with per-user completion info. */
public record AssignmentResponse(
        Long id,
        String title,
        String description,
        SubjectSummary subject,
        AuthorSummary author,
        Instant dueAt,
        String link,
        AttachmentSummary attachment,
        AssignmentStatus status,
        boolean completedByMe,
        long completedCount) {

    public record SubjectSummary(Long id, String code) { }

    public record AuthorSummary(Long id, String name) { }

    public record AttachmentSummary(Long id, String name, String url) { }
}
