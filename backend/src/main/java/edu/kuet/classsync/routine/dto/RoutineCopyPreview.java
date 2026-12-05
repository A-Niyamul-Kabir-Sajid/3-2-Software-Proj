package edu.kuet.classsync.routine.dto;

import java.util.List;

/** Preview of what copying selected slots will add, replace in the destination section, or flag across sections. */
public record RoutineCopyPreview(
        Long sourceSectionId,
        String sourceSectionName,
        Long targetSectionId,
        String targetSectionName,
        List<SectionRoutineSlotResponse> toAdd,
        List<SectionRoutineSlotResponse> toReplace,
        List<TeacherConflict> teacherConflicts,
        boolean requiresReplaceConfirmation) { }
