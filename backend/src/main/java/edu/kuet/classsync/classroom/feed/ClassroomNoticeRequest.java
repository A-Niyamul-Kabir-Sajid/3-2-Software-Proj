package edu.kuet.classsync.classroom.feed;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Request payload for creating or updating a classroom notice with optional section & subject tags. */
public record ClassroomNoticeRequest(
        @NotBlank @Size(max = 150) String title,
        @Size(max = 5000) String body,
        boolean pinned,
        List<Long> sectionIds,
        List<Long> subjectIds) { }
