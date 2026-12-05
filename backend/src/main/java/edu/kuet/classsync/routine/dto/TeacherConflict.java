package edu.kuet.classsync.routine.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.DayOfWeek;
import java.time.LocalTime;

/** Flag indicating that the assigned teacher overlaps with another section's slot at the same time. */
public record TeacherConflict(
        Long conflictingSlotId,
        Long conflictingSectionId,
        String conflictingSectionName,
        Long teacherId,
        String teacherName,
        DayOfWeek day,
        @JsonFormat(pattern = "HH:mm") LocalTime start,
        @JsonFormat(pattern = "HH:mm") LocalTime end,
        String subjectCode) { }
