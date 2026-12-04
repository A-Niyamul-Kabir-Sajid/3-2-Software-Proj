package edu.kuet.classsync.rag.command;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record RoutineSlotPreview(
        Long slotId,
        String subjectCode,
        DayOfWeek day,
        LocalTime startTime,
        LocalTime endTime,
        String room) { }
