package edu.kuet.classsync.rag.classroom;

import static org.assertj.core.api.Assertions.assertThat;

import edu.kuet.classsync.rag.classroom.ClassroomIntentParser.ClassroomIntentType;
import edu.kuet.classsync.rag.classroom.ClassroomIntentParser.ParsedClassroomIntent;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class ClassroomIntentParserTest {

    // Fixed clock: Tuesday, 2026-12-08T04:00:00Z (10:00 Asia/Dhaka)
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-08T04:00:00Z"), ZoneId.of("UTC"));
    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");

    private final ClassroomIntentParser parser = new ClassroomIntentParser();

    @Test
    void parsesTeacherCourseworkBatchWithFormAssignmentAndFridayDeadline() {
        ParsedClassroomIntent parsed = parser.parse(
                "Set the form URL to https://forms.example/1, assignment URL to https://asg.example/2 and deadline to Friday at 5.",
                FIXED_CLOCK, DHAKA);

        assertThat(parsed.type()).isEqualTo(ClassroomIntentType.COURSEWORK_BATCH_UPDATE);
        assertThat(parsed.wantsFormUpdate()).isTrue();
        assertThat(parsed.formUrl()).isEqualTo("https://forms.example/1");
        assertThat(parsed.wantsAssignmentUpdate()).isTrue();
        assertThat(parsed.assignmentUrl()).isEqualTo("https://asg.example/2");
        assertThat(parsed.deadlineInstant())
                .isEqualTo(ZonedDateTime.of(2026, 12, 11, 17, 0, 0, 0, DHAKA).toInstant());
    }

    @Test
    void courseworkBatchClarifiesWhenDeadlineTimeMissingOrUrlInvalid() {
        ParsedClassroomIntent missingTime = parser.parse(
                "Set the form URL to https://forms.example/1 and deadline to Friday",
                FIXED_CLOCK, DHAKA);
        assertThat(missingTime.type()).isEqualTo(ClassroomIntentType.CLARIFY);
        assertThat(missingTime.clarification()).contains("date and time");

        ParsedClassroomIntent invalidUrl = parser.parse(
                "Set the form URL to ftp://bad.example/file",
                FIXED_CLOCK, DHAKA);
        assertThat(invalidUrl.type()).isEqualTo(ClassroomIntentType.CLARIFY);
        assertThat(invalidUrl.clarification()).contains("http:// or https://");
    }

    @Test
    void parsesSingleOccurrenceCancelForTeacherAndDay() {
        ParsedClassroomIntent parsed = parser.parse(
                "Cancel Sadia ma'am's Thursday class",
                FIXED_CLOCK, DHAKA);

        assertThat(parsed.type()).isEqualTo(ClassroomIntentType.CANCEL_CLASS);
        assertThat(parsed.recurring()).isFalse();
        assertThat(parsed.teacherHint()).isEqualTo("Sadia");
        assertThat(parsed.dayOfWeek()).isEqualTo(DayOfWeek.THURSDAY);
    }

    @Test
    void parsesRecurringCancelAndSectionHint() {
        ParsedClassroomIntent parsed = parser.parse(
                "Cancel Sadia ma'am's recurring Thursday class in Section A",
                FIXED_CLOCK, DHAKA);

        assertThat(parsed.type()).isEqualTo(ClassroomIntentType.CANCEL_CLASS);
        assertThat(parsed.recurring()).isTrue();
        assertThat(parsed.teacherHint()).isEqualTo("Sadia");
        assertThat(parsed.dayOfWeek()).isEqualTo(DayOfWeek.THURSDAY);
        assertThat(parsed.sectionHint()).isEqualTo("A");
    }

    @Test
    void parsesRescheduleWithNewTimeAndClarifiesWhenTimeMissing() {
        ParsedClassroomIntent withTime = parser.parse(
                "Reschedule Sadia ma'am's Thursday class in Section A to 14:00",
                FIXED_CLOCK, DHAKA);
        assertThat(withTime.type()).isEqualTo(ClassroomIntentType.RESCHEDULE_CLASS);
        assertThat(withTime.recurring()).isFalse();
        assertThat(withTime.teacherHint()).isEqualTo("Sadia");
        assertThat(withTime.dayOfWeek()).isEqualTo(DayOfWeek.THURSDAY);
        assertThat(withTime.sectionHint()).isEqualTo("A");
        assertThat(withTime.newStartTime()).isEqualTo(LocalTime.of(14, 0));

        ParsedClassroomIntent missingTime = parser.parse(
                "Reschedule Sadia ma'am's Thursday class",
                FIXED_CLOCK, DHAKA);
        assertThat(missingTime.type()).isEqualTo(ClassroomIntentType.CLARIFY);
        assertThat(missingTime.clarification()).contains("new time");
    }

    @Test
    void routesGeneralQuestionsToQuestionIntent() {
        ParsedClassroomIntent q = parser.parse(
                "When is Sadia ma'am's Thursday class?",
                FIXED_CLOCK, DHAKA);
        assertThat(q.type()).isEqualTo(ClassroomIntentType.QUESTION);
    }
}
