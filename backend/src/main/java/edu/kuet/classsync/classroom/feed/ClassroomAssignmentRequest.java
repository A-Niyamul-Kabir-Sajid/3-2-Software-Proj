package edu.kuet.classsync.classroom.feed;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Request payload for creating or updating a classroom assignment with 0..N section & subject tags. */
public record ClassroomAssignmentRequest(
        @NotBlank @Size(max = 150) String title,
        @Size(max = 5000) String description,
        Instant dueAt,
        @Size(max = 500) String link,
        Long attachmentId,
        List<Long> sectionIds,
        List<Long> subjectIds) { }
