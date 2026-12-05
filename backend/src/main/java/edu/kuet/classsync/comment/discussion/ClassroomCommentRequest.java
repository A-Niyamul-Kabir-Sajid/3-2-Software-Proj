package edu.kuet.classsync.comment.discussion;

import edu.kuet.classsync.comment.entity.CommentVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Request payload for posting a root or threaded reply comment inside a classroom assignment. */
public record ClassroomCommentRequest(
        Long parentId,
        @NotBlank @Size(max = 1000) String text,
        CommentVisibility visibility,
        List<Long> recipientIds) { }
