package edu.kuet.classsync.routine.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Section-scoped routine slot view, including optional dated exception overlay and teacher conflict flags. */
public record SectionRoutineSlotResponse(
        Long id,
        Long sectionId,
        String sectionName,
        DayOfWeek day,
        LocalDate date,
        @JsonFormat(pattern = "HH:mm") LocalTime start,
        @JsonFormat(pattern = "HH:mm") LocalTime end,
        String room,
        RoutineSlotResponse.SubjectSummary subject,
        RoutineSlotResponse.TeacherSummary teacher,
        boolean cancelled,
        RoutineExceptionResponse exception,
        List<TeacherConflict> teacherConflicts) { }
