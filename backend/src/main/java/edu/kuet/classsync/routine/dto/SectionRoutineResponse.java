package edu.kuet.classsync.routine.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

/** Section-specific weekly routine grouped by day, optionally bound to a calendar week for dated exceptions. */
public record SectionRoutineResponse(
        Long classroomId,
        Long sectionId,
        String sectionName,
        LocalDate weekStart,
        LocalDate weekEnd,
        List<DayGroup> days,
        int totalSlots,
        int activeSlots,
        List<TeacherConflict> teacherConflicts) {

    public record DayGroup(DayOfWeek day, LocalDate date, List<SectionRoutineSlotResponse> slots) { }
}
