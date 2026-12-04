package edu.kuet.classsync.rag.intent;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record ParsedIntent(
        IntentType type,
        String subjectCode,
        DayOfWeek day,
        LocalTime fromTime,
        LocalTime toTime,
        String title,
        String body,
        String clarification) {

    public static ParsedIntent question() {
        return new ParsedIntent(IntentType.QUESTION, null, null, null, null, null, null, null);
    }

    public static ParsedIntent clarify(String question) {
        return new ParsedIntent(IntentType.CLARIFY, null, null, null, null, null, null, question);
    }
}
