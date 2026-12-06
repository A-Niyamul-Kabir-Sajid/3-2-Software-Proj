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

        ParsedClassroomIntent q2 = parser.parse(
                "How do I add a notice or assignment?",
                FIXED_CLOCK, DHAKA);
        assertThat(q2.type()).isEqualTo(ClassroomIntentType.QUESTION);
    }

    @Test
    void parsesCreateNoticeWithSafeColonAndTags() {
        ParsedClassroomIntent parsed = parser.parse(
                "Post pinned notice for Section A: Lab Update: Tomorrow lab starts at 10:00 AM in Room B-306 for CSE 3209",
                FIXED_CLOCK, DHAKA);

        assertThat(parsed.type()).isEqualTo(ClassroomIntentType.CREATE_NOTICE);
        assertThat(parsed.create().title()).isEqualTo("Lab Update");
        assertThat(parsed.create().body()).contains("10:00 AM");
        assertThat(parsed.create().pinned()).isTrue();
        assertThat(parsed.create().sectionHints()).contains("A");
        assertThat(parsed.create().subjectCodes()).contains("CSE3209");
    }

    @Test
    void parsesCreateAssignmentFormPollAndRoutineSlot() {
        ParsedClassroomIntent asg = parser.parse(
                "Add assignment: Socket Lab 4 due Friday at 5pm link https://asg.example/4 for Section 1 CSE 3209",
                FIXED_CLOCK, DHAKA);
        assertThat(asg.type()).isEqualTo(ClassroomIntentType.CREATE_ASSIGNMENT);
        assertThat(asg.create().title()).isEqualTo("Socket Lab 4");
        assertThat(asg.create().url()).isEqualTo("https://asg.example/4");
        assertThat(asg.create().deadline())
                .isEqualTo(ZonedDateTime.of(2026, 12, 11, 17, 0, 0, 0, DHAKA).toInstant());
        assertThat(asg.create().sectionHints()).contains("1");
        assertThat(asg.create().subjectCodes()).contains("CSE3209");

        ParsedClassroomIntent form = parser.parse(
                "Add form: Viva Slot Selection url https://forms.example/viva deadline tomorrow at 6pm",
                FIXED_CLOCK, DHAKA);
        assertThat(form.type()).isEqualTo(ClassroomIntentType.CREATE_FORM);
        assertThat(form.create().title()).isEqualTo("Viva Slot Selection");
        assertThat(form.create().url()).isEqualTo("https://forms.example/viva");
        assertThat(form.create().deadline())
                .isEqualTo(ZonedDateTime.of(2026, 12, 9, 18, 0, 0, 0, DHAKA).toInstant());

        ParsedClassroomIntent formMissingUrl = parser.parse(
                "Add form: Viva Slot Selection deadline Friday",
                FIXED_CLOCK, DHAKA);
        assertThat(formMissingUrl.type()).isEqualTo(ClassroomIntentType.CLARIFY);
        assertThat(formMissingUrl.clarification()).contains("http:// or https://");

        ParsedClassroomIntent poll = parser.parse(
                "Create anonymous poll: Preferred makeup slot? options: Sunday 2pm, Monday 3pm, Tuesday 4pm",
                FIXED_CLOCK, DHAKA);
        assertThat(poll.type()).isEqualTo(ClassroomIntentType.CREATE_POLL);
        assertThat(poll.create().title()).isEqualTo("Preferred makeup slot?");
        assertThat(poll.create().anonymous()).isTrue();
        assertThat(poll.create().options()).containsExactly("Sunday 2pm", "Monday 3pm", "Tuesday 4pm");

        ParsedClassroomIntent slot = parser.parse(
                "Add class CSE 3209 in Section 1 on Thursday 14:00-15:00 room B-306 with Waliul sir",
                FIXED_CLOCK, DHAKA);
        assertThat(slot.type()).isEqualTo(ClassroomIntentType.ADD_ROUTINE_SLOT);
        assertThat(slot.create().subjectCodes()).contains("CSE3209");
        assertThat(slot.create().sectionHints()).contains("1");
        assertThat(slot.create().day()).isEqualTo(DayOfWeek.THURSDAY);
        assertThat(slot.create().startTime()).isEqualTo(LocalTime.of(14, 0));
        assertThat(slot.create().endTime()).isEqualTo(LocalTime.of(15, 0));
        assertThat(slot.create().room()).isEqualTo("B-306");
        assertThat(slot.create().teacherHint()).isEqualTo("Waliul");
    }

    @Test
    void parsesDeadlineOnlyUpdateWithTitleHintAndRoomOnlyOrTomorrowRoutineChanges() {
        ParsedClassroomIntent updateByTitle = parser.parse(
                "Extend Socket Lab assignment deadline to Friday at 6pm",
                FIXED_CLOCK, DHAKA);
        assertThat(updateByTitle.type()).isEqualTo(ClassroomIntentType.COURSEWORK_BATCH_UPDATE);
        assertThat(updateByTitle.wantsAssignmentUpdate()).isTrue();
        assertThat(updateByTitle.assignmentTitleHint()).isEqualTo("Socket Lab");
        assertThat(updateByTitle.deadlineInstant())
                .isEqualTo(ZonedDateTime.of(2026, 12, 11, 18, 0, 0, 0, DHAKA).toInstant());

        ParsedClassroomIntent cancelTomorrow = parser.parse(
                "Cancel tomorrow's CSE 3209 class in Section A",
                FIXED_CLOCK, DHAKA);
        assertThat(cancelTomorrow.type()).isEqualTo(ClassroomIntentType.CANCEL_CLASS);
        assertThat(cancelTomorrow.explicitDate()).isEqualTo(java.time.LocalDate.of(2026, 12, 9));
        assertThat(cancelTomorrow.dayOfWeek()).isEqualTo(DayOfWeek.WEDNESDAY);
        assertThat(cancelTomorrow.subjectCode()).isEqualTo("CSE3209");

        ParsedClassroomIntent moveRoomOnly = parser.parse(
                "Move Thursday's CSE 3209 class in Section A to room 405",
                FIXED_CLOCK, DHAKA);
        assertThat(moveRoomOnly.type()).isEqualTo(ClassroomIntentType.RESCHEDULE_CLASS);
        assertThat(moveRoomOnly.newRoom()).isEqualTo("405");
        assertThat(moveRoomOnly.newStartTime()).isNull();

        ParsedClassroomIntent updNotice = parser.parse(
                "Update notice 'Lab Update': Lab moved to Room B-308",
                FIXED_CLOCK, DHAKA);
        assertThat(updNotice.type()).isEqualTo(ClassroomIntentType.UPDATE_NOTICE);
        assertThat(updNotice.create().title()).isEqualTo("Lab Update");
        assertThat(updNotice.create().body()).isEqualTo("Lab moved to Room B-308");

        ParsedClassroomIntent pinNotice = parser.parse("Pin notice Lab Update", FIXED_CLOCK, DHAKA);
        assertThat(pinNotice.type()).isEqualTo(ClassroomIntentType.UPDATE_NOTICE);
        assertThat(pinNotice.create().title()).isEqualTo("Lab Update");
        assertThat(pinNotice.create().pinned()).isTrue();
    }
}
