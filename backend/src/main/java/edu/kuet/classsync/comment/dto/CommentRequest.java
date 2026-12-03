package edu.kuet.classsync.comment.dto;

import edu.kuet.classsync.comment.entity.CommentVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request payload for posting a comment on an assignment. */
public record CommentRequest(
        @NotBlank @Size(max = 1000) String text,
        CommentVisibility visibility) { }
