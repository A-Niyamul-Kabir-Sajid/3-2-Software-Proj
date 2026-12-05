package edu.kuet.classsync.rag.intent;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class IntentParserTest {

    private final IntentParser parser = new IntentParser();

    @Test
    void movePrompt_parsesSubjectDayAndTimes() {
        ParsedIntent intent = parser.parse("Move Sunday CSE 3201 from 08:00 to 10:00");

        assertThat(intent.type()).isEqualTo(IntentType.UPDATE_ROUTINE);
        assertThat(intent.subjectCode()).isEqualTo("CSE3201");
        assertThat(intent.day()).isEqualTo(DayOfWeek.SUNDAY);
        assertThat(intent.fromTime()).isEqualTo(LocalTime.of(8, 0));
        assertThat(intent.toTime()).isEqualTo(LocalTime.of(10, 0));
    }

    @Test
    void ambiguousPrompt_returnsClarify() {
        ParsedIntent intent = parser.parse("Move Sunday CSE 3201");

        assertThat(intent.type()).isEqualTo(IntentType.CLARIFY);
        assertThat(intent.clarification()).contains("subject code, day, and new start time");
    }
}
