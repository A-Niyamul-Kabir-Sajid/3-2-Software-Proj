package edu.kuet.classsync.rag.intent;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Deterministic parser for the assistant's supported routine and notice actions. */
@Component
public class IntentParser {

    private static final Pattern SUBJECT_CODE = Pattern.compile("\\b([A-Z]{2,})[\\s-]*(\\d{3,4})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DAY = Pattern.compile(
            "\\b(SUNDAY|MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TARGET_TIME = Pattern.compile(
            "\\b(?:to|at)\\s+(\\d{1,2}:\\d{2})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FROM_TIME = Pattern.compile(
            "\\bfrom\\s+(\\d{1,2}:\\d{2})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ACTION = Pattern.compile("\\b(move|shift|change)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOTICE = Pattern.compile(
            "^\\s*post\\s+(?:a\\s+)?notice\\s*(?:[:\\-]\\s*)?(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    public ParsedIntent parse(String prompt) {
        String text = prompt == null ? "" : prompt.trim();
        Matcher notice = NOTICE.matcher(text);
        if (notice.matches()) {
            return parseNotice(notice.group(1).trim());
        }

        if (!ACTION.matcher(text).find()) {
            return ParsedIntent.question();
        }

        Matcher subject = SUBJECT_CODE.matcher(text);
        Matcher day = DAY.matcher(text);
        Matcher targetTime = TARGET_TIME.matcher(text);
        if (!subject.find() || !day.find() || !targetTime.find()) {
            return ParsedIntent.clarify("Please include the subject code, day, and new start time.");
        }

        String subjectCode = (subject.group(1) + subject.group(2)).toUpperCase(Locale.ROOT);
        LocalTime target = parseTime(targetTime.group(1));
        if (target == null) {
            return ParsedIntent.clarify("What new start time should I use? Please use HH:mm.");
        }
        LocalTime from = null;
        Matcher fromTime = FROM_TIME.matcher(text);
        if (fromTime.find()) {
            from = parseTime(fromTime.group(1));
            if (from == null) {
                return ParsedIntent.clarify("What is the current start time? Please use HH:mm.");
            }
        }

        return new ParsedIntent(
                IntentType.UPDATE_ROUTINE,
                subjectCode,
                DayOfWeek.valueOf(day.group(1).toUpperCase(Locale.ROOT)),
                from,
                target,
                null,
                null,
                null);
    }

    private static ParsedIntent parseNotice(String content) {
        if (content.isBlank()) {
            return ParsedIntent.clarify("What should the notice say?");
        }
        int separator = content.indexOf(':');
        if (separator <= 0 || separator == content.length() - 1) {
            return ParsedIntent.clarify("Please provide a notice title and body, separated by a colon.");
        }
        String title = content.substring(0, separator).trim();
        String body = content.substring(separator + 1).trim();
        if (title.isBlank() || body.isBlank()) {
            return ParsedIntent.clarify("Please provide both a notice title and body.");
        }
        return new ParsedIntent(IntentType.CREATE_NOTICE, null, null, null, null, title, body, null);
    }

    private static LocalTime parseTime(String value) {
        try {
            return LocalTime.parse(value, DateTimeFormatter.ofPattern("H:mm"));
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
