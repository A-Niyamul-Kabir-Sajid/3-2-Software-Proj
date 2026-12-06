package edu.kuet.classsync.rag.classroom;

import java.net.URI;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Deterministic intent parser for E14 classroom coursework batch updates and CR routine actions. */
@Component
public class ClassroomIntentParser {

    public enum ClassroomIntentType {
        QUESTION,
        CLARIFY,
        COURSEWORK_BATCH_UPDATE,
        CANCEL_CLASS,
        RESCHEDULE_CLASS
    }

    public record ParsedClassroomIntent(
            ClassroomIntentType type,
            String clarification,
            // Coursework batch fields
            boolean wantsFormUpdate,
            String formTitleHint,
            String formUrl,
            boolean wantsAssignmentUpdate,
            String assignmentTitleHint,
            String assignmentUrl,
            boolean genericDeadlineUpdate,
            Instant deadlineInstant,
            // Routine action fields
            boolean recurring,
            DayOfWeek dayOfWeek,
            LocalDate explicitDate,
            String teacherHint,
            String subjectCode,
            String sectionHint,
            LocalTime fromTime,
            DayOfWeek newDay,
            LocalTime newStartTime,
            LocalTime newEndTime,
            String newRoom) {

        static ParsedClassroomIntent question() {
            return new ParsedClassroomIntent(
                    ClassroomIntentType.QUESTION, null,
                    false, null, null, false, null, null, false, null,
                    false, null, null, null, null, null, null, null, null, null, null);
        }

        static ParsedClassroomIntent clarify(String clarification) {
            return new ParsedClassroomIntent(
                    ClassroomIntentType.CLARIFY, clarification,
                    false, null, null, false, null, null, false, null,
                    false, null, null, null, null, null, null, null, null, null, null);
        }
    }

    private static final Set<String> NON_SUBJECT_PREFIXES = Set.of("ROOM", "SEC", "SECTION", "AT", "TO", "FROM");
    private static final Set<String> STOP_HINT_WORDS = Set.of(
            "the", "my", "a", "an", "to", "for", "of", "and", "set", "update", "change", "url", "link");

    private static final Pattern COURSEWORK_VERB = Pattern.compile(
            "\\b(set|update|change)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern COURSEWORK_KEYWORD = Pattern.compile(
            "\\b(form\\s+(?:url|link)|assignment\\s+(?:url|link)|deadline|due\\s*(?:date|at)|form|assignment)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern FORM_URL_CLAUSE = Pattern.compile(
            "(?:(?:\"([^\"]+)\"|'([^']+)'|([A-Za-z0-9][A-Za-z0-9\\s_-]{0,30}?))\\s+)?form\\s+(?:url|link)\\s+(?:to|as|=)?\\s*(\\S+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ASSIGNMENT_URL_CLAUSE = Pattern.compile(
            "(?:(?:\"([^\"]+)\"|'([^']+)'|([A-Za-z0-9][A-Za-z0-9\\s_-]{0,30}?))\\s+)?assignment\\s+(?:url|link)\\s+(?:to|as|=)?\\s*(\\S+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DEADLINE_CLAUSE = Pattern.compile(
            "\\b(?:deadline|due\\s*(?:date|at)?)\\s+(?:to|at|on|is|=)?\\s*([^,;\\n]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DEADLINE_NO_TIME_STOP = Pattern.compile(
            "(?i)^(.*?)(?:\\s+(?:and\\s+(?:form|assignment)|for\\s+(?:form|assignment)))\\b.*$");

    private static final Pattern CANCEL_VERB = Pattern.compile(
            "\\b(cancel|call\\s+off)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern RESCHEDULE_VERB = Pattern.compile(
            "\\b(reschedule|move|shift)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern RECURRING_MARKER = Pattern.compile(
            "\\b(recurring|permanently|weekly|every\\s+(?:sun|mon|tues|wednes|thurs|fri|satur)day|all\\s+(?:sun|mon|tues|wednes|thurs|fri|satur)days)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern ISO_DATE = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern DAY = Pattern.compile(
            "\\b(SUNDAY|MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SUBJECT_CODE = Pattern.compile(
            "\\b([A-Za-z]{2,6})[\\s-]*(\\d{3,4})\\b");
    private static final Pattern SECTION_HINT = Pattern.compile(
            "\\b(?:section|sec)\\s*[-:]?\\s*([A-Za-z0-9_-]+)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TEACHER_HONORIFIC = Pattern.compile(
            "([A-Za-z][A-Za-z.\\s]{0,35}?)\\s+(?:ma'am|mam|madam|sir)(?:['’]s)?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TEACHER_TITLE = Pattern.compile(
            "\\b(?:dr\\.?|prof\\.?|teacher)\\s+([A-Za-z][A-Za-z.]{1,30})(?:['’]s)?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FROM_TIME = Pattern.compile(
            "\\b(?:from|at)\\s+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TO_TIME_RANGE = Pattern.compile(
            "\\bto\\s+(?:(?:SUNDAY|MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY)\\s+(?:at\\s+)?)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)(?:\\s*-\\s*(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?))?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TO_DAY = Pattern.compile(
            "\\bto\\s+(SUNDAY|MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NEW_ROOM = Pattern.compile(
            "\\b(?:in\\s+)?room\\s+([A-Za-z0-9_-]+)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern ISO_DATETIME = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2})(?:[T\\s]+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?))?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern RELATIVE_DAY_TIME = Pattern.compile(
            "^(today|tomorrow)(?:\\s+(?:at\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?))?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern WEEKDAY_TIME = Pattern.compile(
            "^(?:(next)\\s+)?(SUNDAY|MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY)(?:\\s+(?:at\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?))?$",
            Pattern.CASE_INSENSITIVE);

    public ParsedClassroomIntent parse(String prompt, Clock clock, ZoneId zone) {
        String text = prompt == null ? "" : prompt.trim();
        if (text.isEmpty()) {
            return ParsedClassroomIntent.question();
        }

        if (isCourseworkIntent(text)) {
            return parseCourseworkBatch(text, clock, zone);
        }

        if (CANCEL_VERB.matcher(text).find()) {
            return parseRoutineIntent(text, ClassroomIntentType.CANCEL_CLASS);
        }

        if (RESCHEDULE_VERB.matcher(text).find()) {
            return parseRoutineIntent(text, ClassroomIntentType.RESCHEDULE_CLASS);
        }

        return ParsedClassroomIntent.question();
    }

    private static boolean isCourseworkIntent(String text) {
        if (!COURSEWORK_VERB.matcher(text).find()) {
            return false;
        }
        if (CANCEL_VERB.matcher(text).find()) {
            return false;
        }
        if (COURSEWORK_KEYWORD.matcher(text).find()) {
            // Avoid stealing routine "change Thursday class" prompts that happen not to mention coursework.
            boolean mentionsClass = text.toLowerCase(Locale.ROOT).contains("class")
                    || text.toLowerCase(Locale.ROOT).contains("routine")
                    || text.toLowerCase(Locale.ROOT).contains("slot");
            boolean mentionsCoursework = text.toLowerCase(Locale.ROOT).contains("form")
                    || text.toLowerCase(Locale.ROOT).contains("assignment")
                    || text.toLowerCase(Locale.ROOT).contains("deadline")
                    || text.toLowerCase(Locale.ROOT).contains("due")
                    || text.toLowerCase(Locale.ROOT).contains("url")
                    || text.toLowerCase(Locale.ROOT).contains("link");
            return mentionsCoursework && (!mentionsClass || text.toLowerCase(Locale.ROOT).contains("assignment")
                    || text.toLowerCase(Locale.ROOT).contains("form"));
        }
        return false;
    }

    private ParsedClassroomIntent parseCourseworkBatch(String text, Clock clock, ZoneId zone) {
        String formUrl = null;
        String formTitleHint = null;
        boolean wantsForm = false;
        Matcher formMatcher = FORM_URL_CLAUSE.matcher(text);
        if (formMatcher.find()) {
            wantsForm = true;
            formTitleHint = extractTitleHint(formMatcher.group(1), formMatcher.group(2), formMatcher.group(3));
            formUrl = stripTrailingPunctuation(formMatcher.group(4));
            if (!isValidHttpUrl(formUrl)) {
                return ParsedClassroomIntent.clarify(
                        "Please provide a valid http:// or https:// URL for the form.");
            }
        } else if (text.toLowerCase(Locale.ROOT).contains("form")) {
            wantsForm = true;
        }

        String assignmentUrl = null;
        String assignmentTitleHint = null;
        boolean wantsAssignment = false;
        Matcher asgMatcher = ASSIGNMENT_URL_CLAUSE.matcher(text);
        if (asgMatcher.find()) {
            wantsAssignment = true;
            assignmentTitleHint = extractTitleHint(asgMatcher.group(1), asgMatcher.group(2), asgMatcher.group(3));
            assignmentUrl = stripTrailingPunctuation(asgMatcher.group(4));
            if (!isValidHttpUrl(assignmentUrl)) {
                return ParsedClassroomIntent.clarify(
                        "Please provide a valid http:// or https:// URL for the assignment.");
            }
        } else if (text.toLowerCase(Locale.ROOT).contains("assignment")) {
            wantsAssignment = true;
        }

        Instant deadlineInstant = null;
        Matcher deadlineMatcher = DEADLINE_CLAUSE.matcher(text);
        if (deadlineMatcher.find()) {
            String rawDeadline = stripTrailingPunctuation(deadlineMatcher.group(1).trim());
            Matcher stop = DEADLINE_NO_TIME_STOP.matcher(rawDeadline);
            if (stop.matches()) {
                rawDeadline = stop.group(1).trim();
            }
            deadlineInstant = parseDeadline(rawDeadline, clock, zone);
            if (deadlineInstant == null) {
                return ParsedClassroomIntent.clarify(
                        "Please specify both the deadline date and time (for example: Friday at 5:00 PM or 2026-12-11 17:00).");
            }
        }

        if (formUrl == null && assignmentUrl == null && deadlineInstant == null) {
            return ParsedClassroomIntent.clarify(
                    "Please specify what to update (form URL, assignment URL, and/or deadline with date and time).");
        }

        boolean genericDeadline = deadlineInstant != null && !wantsForm && !wantsAssignment;
        return new ParsedClassroomIntent(
                ClassroomIntentType.COURSEWORK_BATCH_UPDATE,
                null,
                wantsForm,
                formTitleHint,
                formUrl,
                wantsAssignment,
                assignmentTitleHint,
                assignmentUrl,
                genericDeadline,
                deadlineInstant,
                false, null, null, null, null, null, null, null, null, null, null);
    }

    private ParsedClassroomIntent parseRoutineIntent(String text, ClassroomIntentType intentType) {
        boolean recurring = RECURRING_MARKER.matcher(text).find();

        LocalDate explicitDate = null;
        Matcher dateMatcher = ISO_DATE.matcher(text);
        if (dateMatcher.find()) {
            try {
                explicitDate = LocalDate.parse(dateMatcher.group(1));
            } catch (DateTimeParseException ignored) {
                return ParsedClassroomIntent.clarify("Could not parse date '" + dateMatcher.group(1) + "'. Use YYYY-MM-DD.");
            }
        }

        DayOfWeek dayOfWeek = null;
        Matcher dayMatcher = DAY.matcher(text);
        if (dayMatcher.find()) {
            dayOfWeek = DayOfWeek.valueOf(dayMatcher.group(1).toUpperCase(Locale.ROOT));
        }
        if (explicitDate != null && dayOfWeek != null && explicitDate.getDayOfWeek() != dayOfWeek) {
            return ParsedClassroomIntent.clarify(
                    "Date " + explicitDate + " is a " + explicitDate.getDayOfWeek()
                            + ", which does not match " + dayOfWeek + ".");
        }
        if (explicitDate != null && dayOfWeek == null) {
            dayOfWeek = explicitDate.getDayOfWeek();
        }

        String teacherHint = extractTeacherHint(text);
        String subjectCode = extractSubjectCode(text);
        String sectionHint = extractSectionHint(text);
        LocalTime fromTime = extractFromTime(text);

        if (dayOfWeek == null && teacherHint == null && subjectCode == null) {
            return ParsedClassroomIntent.clarify(
                    "Which class would you like to " + (intentType == ClassroomIntentType.CANCEL_CLASS ? "cancel" : "reschedule")
                            + "? Include the day, teacher, or subject code.");
        }

        DayOfWeek newDay = null;
        LocalTime newStart = null;
        LocalTime newEnd = null;
        String newRoom = null;

        if (intentType == ClassroomIntentType.RESCHEDULE_CLASS) {
            Matcher toDayMatcher = TO_DAY.matcher(text);
            if (toDayMatcher.find()) {
                newDay = DayOfWeek.valueOf(toDayMatcher.group(1).toUpperCase(Locale.ROOT));
            }
            Matcher toTimeMatcher = TO_TIME_RANGE.matcher(text);
            if (toTimeMatcher.find()) {
                newStart = parseTimeFlexible(toTimeMatcher.group(1));
                if (toTimeMatcher.group(2) != null) {
                    newEnd = parseTimeFlexible(toTimeMatcher.group(2));
                }
            }
            if (newStart == null) {
                return ParsedClassroomIntent.clarify(
                        "What new time should this class be rescheduled to? (for example: 14:00 or 2:00 PM)");
            }
            if (newEnd != null && !newEnd.isAfter(newStart)) {
                return ParsedClassroomIntent.clarify("The rescheduled end time must be after the start time.");
            }
            Matcher roomMatcher = NEW_ROOM.matcher(text);
            if (roomMatcher.find()) {
                newRoom = roomMatcher.group(1).trim();
            }
        }

        return new ParsedClassroomIntent(
                intentType,
                null,
                false, null, null, false, null, null, false, null,
                recurring,
                dayOfWeek,
                explicitDate,
                teacherHint,
                subjectCode,
                sectionHint,
                fromTime,
                newDay,
                newStart,
                newEnd,
                newRoom);
    }

    private static String extractTitleHint(String g1, String g2, String g3) {
        String raw = g1 != null ? g1 : (g2 != null ? g2 : g3);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String[] words = raw.trim().split("\\s+");
        StringBuilder kept = new StringBuilder();
        for (String w : words) {
            String lower = w.toLowerCase(Locale.ROOT);
            if (!STOP_HINT_WORDS.contains(lower)) {
                if (!kept.isEmpty()) {
                    kept.append(' ');
                }
                kept.append(w);
            }
        }
        String hint = kept.toString().trim();
        return hint.isEmpty() ? null : hint;
    }

    private static String extractTeacherHint(String text) {
        Matcher honorific = TEACHER_HONORIFIC.matcher(text);
        if (honorific.find()) {
            String cleaned = cleanTeacherHint(honorific.group(1));
            if (cleaned != null) {
                return cleaned;
            }
        }
        Matcher title = TEACHER_TITLE.matcher(text);
        if (title.find()) {
            return cleanTeacherHint(title.group(1));
        }
        return null;
    }

    private static String cleanTeacherHint(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim()
                .replaceAll("(?i)^(?:(?:cancel|reschedule|move|shift|call\\s+off|of|for|by|the)\\s+)+", "")
                .replaceAll("['’]s$", "")
                .replaceAll("[.,!?]+$", "")
                .trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        // If multiple leading words precede the name (e.g. "cancel Sadia"), keep the trailing token(s) after verbs.
        String[] parts = trimmed.split("\\s+");
        if (parts.length > 2) {
            trimmed = parts[parts.length - 1];
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String extractSubjectCode(String text) {
        Matcher matcher = SUBJECT_CODE.matcher(text);
        while (matcher.find()) {
            String prefix = matcher.group(1).toUpperCase(Locale.ROOT);
            if (!NON_SUBJECT_PREFIXES.contains(prefix)) {
                return prefix + matcher.group(2);
            }
        }
        return null;
    }

    private static String extractSectionHint(String text) {
        Matcher matcher = SECTION_HINT.matcher(text);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        if (Pattern.compile("\\bGeneral\\b", Pattern.CASE_INSENSITIVE).matcher(text).find()) {
            return "General";
        }
        return null;
    }

    private static LocalTime extractFromTime(String text) {
        String beforeTo = text.replaceFirst("(?i)\\s+\\bto\\b.*$", "");
        Matcher matcher = FROM_TIME.matcher(beforeTo);
        if (matcher.find()) {
            return parseTimeFlexible(matcher.group(1));
        }
        return null;
    }

    private static Instant parseDeadline(String raw, Clock clock, ZoneId zone) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(zone));

        Matcher iso = ISO_DATETIME.matcher(raw);
        if (iso.matches()) {
            if (iso.group(2) == null) {
                return null;
            }
            LocalDate date = LocalDate.parse(iso.group(1));
            LocalTime time = parseTimeFlexible(iso.group(2));
            if (time == null) {
                return null;
            }
            return ZonedDateTime.of(date, time, zone).toInstant();
        }

        Matcher rel = RELATIVE_DAY_TIME.matcher(raw);
        if (rel.matches()) {
            if (rel.group(2) == null) {
                return null;
            }
            LocalTime time = parseTimeFlexible(rel.group(2));
            if (time == null) {
                return null;
            }
            LocalDate baseDate = "tomorrow".equalsIgnoreCase(rel.group(1))
                    ? now.toLocalDate().plusDays(1)
                    : now.toLocalDate();
            return ZonedDateTime.of(baseDate, time, zone).toInstant();
        }

        Matcher week = WEEKDAY_TIME.matcher(raw);
        if (week.matches()) {
            if (week.group(3) == null) {
                return null;
            }
            LocalTime time = parseTimeFlexible(week.group(3));
            if (time == null) {
                return null;
            }
            boolean forceNext = week.group(1) != null;
            DayOfWeek targetDay = DayOfWeek.valueOf(week.group(2).toUpperCase(Locale.ROOT));
            LocalDate candidate = now.toLocalDate().with(
                    forceNext ? TemporalAdjusters.next(targetDay) : TemporalAdjusters.nextOrSame(targetDay));
            LocalDateTime candidateDt = LocalDateTime.of(candidate, time);
            if (!forceNext && candidate.equals(now.toLocalDate()) && !candidateDt.isAfter(now.toLocalDateTime())) {
                candidate = candidate.plusWeeks(1);
            }
            return ZonedDateTime.of(candidate, time, zone).toInstant();
        }

        return null;
    }

    static LocalTime parseTimeFlexible(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String normalized = token.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        boolean hasAm = normalized.endsWith("am");
        boolean hasPm = normalized.endsWith("pm");
        String digits = (hasAm || hasPm) ? normalized.substring(0, normalized.length() - 2) : normalized;
        int hour;
        int minute = 0;
        try {
            if (digits.contains(":")) {
                String[] parts = digits.split(":");
                if (parts.length != 2) {
                    return null;
                }
                hour = Integer.parseInt(parts[0]);
                minute = Integer.parseInt(parts[1]);
            } else {
                hour = Integer.parseInt(digits);
            }
        } catch (NumberFormatException ex) {
            return null;
        }
        if (minute < 0 || minute > 59) {
            return null;
        }
        if (hasAm || hasPm) {
            if (hour < 1 || hour > 12) {
                return null;
            }
            if (hasAm) {
                hour = (hour == 12) ? 0 : hour;
            } else {
                hour = (hour == 12) ? 12 : hour + 12;
            }
        } else {
            if (hour < 0 || hour > 23) {
                return null;
            }
            // Bare single-digit academic hours like "at 5" resolve to 17:00 (afternoon), 8-11 to morning.
            if (!digits.contains(":") && hour >= 1 && hour <= 7) {
                hour += 12;
            }
        }
        return LocalTime.of(hour, minute);
    }

    private static String stripTrailingPunctuation(String value) {
        if (value == null) {
            return null;
        }
        return value.replaceAll("[.,;!?]+$", "").trim();
    }

    private static boolean isValidHttpUrl(String raw) {
        try {
            URI uri = URI.create(raw);
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null && !uri.getHost().isBlank();
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
