package edu.kuet.classsync.rag.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.notice.service.NoticeService;
import edu.kuet.classsync.rag.intent.IntentParser;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.routine.service.RoutineService;
import edu.kuet.classsync.subject.entity.Subject;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class CommandFactoryTest {

    @Test
    void multipleMatchingRoutineSlots_returnsClarifyWithOptions() {
        RoutineSlot first = slot(LocalTime.of(8, 0));
        RoutineSlot second = slot(LocalTime.of(13, 0));
        RoutineSlotRepository slots = mock(RoutineSlotRepository.class);
        given(slots.findAllByOrderByDayAscStartTimeAsc()).willReturn(List.of(first, second));
        CommandFactory factory = new CommandFactory(
                slots, mock(RoutineService.class), mock(NoticeService.class), new ObjectMapper());

        CommandResolution resolution = factory.from(
                new IntentParser().parse("Move Sunday CSE 3201 to 10:00"), null);

        assertThat(resolution.command()).isNull();
        assertThat(resolution.clarification()).contains("08:00", "13:00");
    }

    private static RoutineSlot slot(LocalTime start) {
        RoutineSlot slot = mock(RoutineSlot.class);
        Subject subject = mock(Subject.class);
        given(slot.getDay()).willReturn(DayOfWeek.SUNDAY);
        given(slot.getStartTime()).willReturn(start);
        given(slot.getSubject()).willReturn(subject);
        given(subject.getCode()).willReturn("CSE3201");
        return slot;
    }
}
