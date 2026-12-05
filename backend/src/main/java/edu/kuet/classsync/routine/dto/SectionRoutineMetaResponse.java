package edu.kuet.classsync.routine.dto;

import edu.kuet.classsync.classroom.ClassroomService;
import java.util.List;

/** Metadata needed by the section routine editor (sections, subjects, and eligible teachers). */
public record SectionRoutineMetaResponse(
        List<ClassroomService.Section> sections,
        List<RoutineSlotResponse.SubjectSummary> subjects,
        List<RoutineSlotResponse.TeacherSummary> teachers) { }
