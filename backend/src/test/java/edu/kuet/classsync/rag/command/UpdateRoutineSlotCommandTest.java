package edu.kuet.classsync.rag.command;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import edu.kuet.classsync.routine.dto.RoutineSlotRequest;
import edu.kuet.classsync.routine.service.RoutineService;
import java.time.DayOfWeek;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UpdateRoutineSlotCommandTest {

    @Mock RoutineService routineService;

    @Test
    void execute_thenUndo_restoresOriginalTime() {
        RoutineSlotRequest before = new RoutineSlotRequest(
                DayOfWeek.SUNDAY, LocalTime.of(8, 0), LocalTime.of(10, 0), "B204", 4L, 7L);
        RoutineSlotRequest after = new RoutineSlotRequest(
                DayOfWeek.SUNDAY, LocalTime.of(10, 0), LocalTime.of(12, 0), "B204", 4L, 7L);
        UpdateRoutineSlotCommand command = new UpdateRoutineSlotCommand(
                routineService, 9L, "CSE3201", before, after, "Move CSE3201 to 10:00");

        command.execute();
        command.undo();

        verify(routineService).updateMatching(9L, before, after);
        verify(routineService).updateMatching(9L, after, before);
        verifyNoMoreInteractions(routineService);
    }
}
