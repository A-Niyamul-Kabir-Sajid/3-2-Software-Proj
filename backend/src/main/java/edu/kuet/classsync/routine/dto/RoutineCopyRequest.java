package edu.kuet.classsync.routine.dto;

import jakarta.validation.constraints.NotNull;
import java.time.DayOfWeek;
import java.util.List;

/** Request payload to preview or execute copying routine slots from one section to another. */
public record RoutineCopyRequest(
        @NotNull Long sourceSectionId,
        @NotNull Long targetSectionId,
        @NotNull CopyScope scope,
        DayOfWeek day,
        List<Long> slotIds,
        boolean replaceConflicting) { }
