package edu.kuet.classsync.routine.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import edu.kuet.classsync.routine.entity.RoutineExceptionType;
import java.time.LocalDate;
import java.time.LocalTime;

/** Public representation of a dated cancellation or override for a routine slot. */
public record RoutineExceptionResponse(
        Long id,
        Long slotId,
        LocalDate date,
        RoutineExceptionType type,
        @JsonFormat(pattern = "HH:mm") LocalTime start,
        @JsonFormat(pattern = "HH:mm") LocalTime end,
        String room,
        RoutineSlotResponse.TeacherSummary teacher,
        String note) { }
