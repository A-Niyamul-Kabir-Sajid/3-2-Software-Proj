package edu.kuet.classsync.routine.dto;

import edu.kuet.classsync.routine.history.RoutineChange;
import java.util.UUID;

/** Classroom routine action-history entry with optional section scope and plain-language summary. */
public record SectionHistoryItem(
        Long id,
        UUID operationId,
        Long sectionId,
        Long slotId,
        String summary,
        RoutineSlotRequest before,
        RoutineSlotRequest after,
        RoutineChange.State state,
        long revision) { }
