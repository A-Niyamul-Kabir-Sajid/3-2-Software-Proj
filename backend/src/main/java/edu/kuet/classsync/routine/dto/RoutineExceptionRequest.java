package edu.kuet.classsync.routine.dto;

import edu.kuet.classsync.routine.entity.RoutineExceptionType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

/** Request payload to cancel or reschedule a single calendar occurrence of a routine slot. */
public record RoutineExceptionRequest(
        @NotNull LocalDate date,
        @NotNull RoutineExceptionType type,
        LocalTime startTime,
        LocalTime endTime,
        @Size(max = 30) String room,
        Long teacherId,
        @Size(max = 250) String note) { }
