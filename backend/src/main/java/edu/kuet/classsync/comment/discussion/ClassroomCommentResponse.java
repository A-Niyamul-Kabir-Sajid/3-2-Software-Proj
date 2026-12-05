package edu.kuet.classsync.comment.discussion;

import edu.kuet.classsync.comment.entity.CommentVisibility;
import java.time.Instant;
import java.util.List;

/** Visible node in a threaded classroom assignment discussion tree. */
public record ClassroomCommentResponse(
        Long id,
        Long assignmentId,
        Long parentId,
        ParticipantSummary author,
        String text,
        CommentVisibility visibility,
        List<ParticipantSummary> recipients,
        int visibleReplyCount,
        Instant createdAt,
        List<ClassroomCommentResponse> replies) { }
