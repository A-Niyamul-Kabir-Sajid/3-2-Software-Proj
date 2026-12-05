package edu.kuet.classsync.comment.dto;

import edu.kuet.classsync.comment.entity.CommentVisibility;
import java.time.Instant;

/** Public representation of an assignment comment. */
public record CommentResponse(
        Long id,
        Long assignmentId,
        AuthorSummary author,
        String text,
        CommentVisibility visibility,
        Instant createdAt) {

    public record AuthorSummary(Long id, String name) { }
}
