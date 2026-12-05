package edu.kuet.classsync.assignment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Request payload for creating or updating an assignment. */
public record AssignmentRequest(
        @NotBlank @Size(max = 150) String title,
        @Size(max = 5000) String description,
        @NotNull Long subjectId,
        Instant dueAt,
        @Size(max = 500) String link,
        Long attachmentId) { }
