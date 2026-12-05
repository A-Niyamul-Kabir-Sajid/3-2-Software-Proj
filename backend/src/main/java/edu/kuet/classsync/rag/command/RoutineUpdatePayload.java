package edu.kuet.classsync.rag.command;

import edu.kuet.classsync.routine.dto.RoutineSlotRequest;

public record RoutineUpdatePayload(
        Long slotId,
        String subjectCode,
        RoutineSlotRequest before,
        RoutineSlotRequest after,
        String summary) { }
