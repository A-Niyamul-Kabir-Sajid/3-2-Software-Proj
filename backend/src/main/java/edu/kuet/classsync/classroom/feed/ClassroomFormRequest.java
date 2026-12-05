package edu.kuet.classsync.classroom.feed;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Request payload for creating or updating a classroom form with section & subject tags. */
public record ClassroomFormRequest(
        @NotBlank @Size(max = 150) String title,
        @Size(max = 5000) String description,
        @NotBlank @Size(max = 500) String url,
        Instant deadline,
        List<Long> sectionIds,
        List<Long> subjectIds) { }
