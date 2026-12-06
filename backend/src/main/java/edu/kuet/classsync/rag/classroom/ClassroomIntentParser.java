package edu.kuet.classsync.rag.classroom;

import java.net.URI;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Deterministic intent parser for E14 classroom creation, coursework batch updates, and CR routine actions. */
@Component
public class ClassroomIntentParser {

    public enum ClassroomIntentType {
        QUESTION,
        CLARIFY,
        COURSEWORK_BATCH_UPDATE,
        CANCEL_CLASS,
        RESCHEDULE_CLASS,
        CREATE_NOTICE,
        UPDATE_NOTICE,
        CREATE_ASSIGNMENT,
        CREATE_FORM,
        CREATE_POLL,
        ADD_ROUTINE_SLOT
    }

    public record CreateSpec(
            String title,
            String body,
            boolean pinned,
            boolean draft,
            String url,
            Instant deadline,
            List<String> options,
            boolean anonymous,
            boolean resultsAfterClose,
            List<String> sectionHints,
            List<String> subjectCodes,
            DayOfWeek day,
            LocalTime startTime,
            LocalTime endTime,
            String room,
            String teacherHint) { }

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
            String newRoom,
            // Creation action fields
            CreateSpec create) {

        static ParsedClassroomIntent question() {
            return new ParsedClassroomIntent(
                    ClassroomIntentType.QUESTION, null,
                    false, null, null, false, null, null, false, null,
                    false, null, null, null, null, null, null, null, null, null, null,
                    null);
        }

        static ParsedClassroomIntent clarify(String clarification) {
            return new ParsedClassroomIntent(
                    ClassroomIntentType.CLARIFY, clarification,
                    false, null, null, false, null, null, false, null,
                    false, null, null, null, null, null, null, null, null, null, null,
                    null);
        }

        static ParsedClassroomIntent creation(ClassroomIntentType type, CreateSpec spec) {
            return new ParsedClassroomIntent(
                    type, null,
                    false, null, null, false, null, null, false, null,
                    false, null, null, null, null, null, null, null, null, null, null,
                    spec);
        }
    }

    private static final Set<String> NON_SUBJECT_PREFIXES = Set.of(
            "ROOM", "RM", "SEC", "SECTION", "AT", "TO", "FROM", "LAB", "QUIZ", "PART", "WEEK", "UNIT", "DAY");
    private static final Set<String> STOP_HINT_WORDS = Set.of(
            "the", "my", "our", "this", "that", "a", "an", "to", "for", "of", "on", "in", "and",
            "set", "update", "change", "extend", "postpone", "edit", "modify", "url", "link",
            "deadline", "due", "date", "form", "assignment", "please");

    private static final Pattern INTERROGATIVE_START = Pattern.compile(
            "^\\s*(?:what|when|where|why|who|which|whose|was|were|is|are|did|do|does|has|have|how)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern POLITE_PREFIX = Pattern.compile(
            "^\\s*(?:(?:please|kindly|can\\s+you|could\\s+you|would\\s+you|help\\s+me(?:\\s+to)?|i\\s+want\\s+to|i'd\\s+like\\s+to|let's)\\s+)+",
            Pattern.CASE_INSENSITIVE);

    // Creation intent starters
    private static final Pattern CREATE_NOTICE_PATTERN = Pattern.compile(
            "^(?:(?:add|create|post|publish|make|new|send|share)\\s+(?:a\\s+|an\\s+|new\\s+)?(?:(pinned?)\\s+)?notice|(?:make\\s+an?\\s+)?announce(?:ment)?)\\b(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern UPDATE_NOTICE_PATTERN = Pattern.compile(
            "^(?:(update|edit|change|modify|pin|unpin)\\s+(?:the\\s+|my\\s+)?)notice\\b(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern CREATE_ASSIGNMENT_PATTERN = Pattern.compile(
            "^(?:add|create|post|publish|make|new)\\s+(?:a\\s+|an\\s+|new\\s+)?(?:(draft)\\s+)?assignment\\b(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern CREATE_FORM_PATTERN = Pattern.compile(
            "^(?:add|create|post|publish|make|new)\\s+(?:a\\s+|an\\s+|new\\s+)?form\\b(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern CREATE_POLL_PATTERN = Pattern.compile(
            "^(?:add|create|post|publish|make|new)\\s+(?:a\\s+|an\\s+|new\\s+)?(?:(anonymous|named)\\s+)?poll\\b(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ADD_ROUTINE_PATTERN = Pattern.compile(
            "^(?:add|create|schedule|insert)\\s+(?:a\\s+|an\\s+|new\\s+|extra\\s+)?(?:(?:routine\\s+)?slot|class|lecture|lab)\\b(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    // Coursework batch update patterns
    private static final Pattern COURSEWORK_VERB = Pattern.compile(
            "\\b(set|update|change|extend|postpone|edit|modify)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern COURSEWORK_KEYWORD = Pattern.compile(
            "\\b(form\\s+(?:url|link)|assignment\\s+(?:url|link)|deadline|due\\s*(?:date|at|by)?|form|assignment)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern FORM_URL_CLAUSE = Pattern.compile(
            "(?:(?:\"([^\"]+)\"|'([^']+)'|([A-Za-z0-9][A-Za-z0-9\\s_-]{0,35}?))\\s+)?form\\s+(?:url|link)\\s+(?:to|as|=|:)?\\s*(\\S+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ASSIGNMENT_URL_CLAUSE = Pattern.compile(
            "(?:(?:\"([^\"]+)\"|'([^']+)'|([A-Za-z0-9][A-Za-z0-9\\s_-]{0,35}?))\\s+)?assignment\\s+(?:url|link)\\s+(?:to|as|=|:)?\\s*(\\S+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FORM_TITLE_BEFORE = Pattern.compile(
            "(?:(?:\"([^\"]+)\"|'([^']+)'|([A-Za-z0-9][A-Za-z0-9\\s_-]{1,40}?))\\s+)form\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ASSIGNMENT_TITLE_BEFORE = Pattern.compile(
            "(?:(?:\"([^\"]+)\"|'([^']+)'|([A-Za-z0-9][A-Za-z0-9\\s_-]{1,40}?))\\s+)assignment\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE_AFTER_OF = Pattern.compile(
            "\\b(?:deadline|due\\s*(?:date|at)?|url|link)\\s+(?:of|for)\\s+(?:\"([^\"]+)\"|'([^']+)'|([^,;\\n]+?))\\s+(?:to|at|on|by|=|:)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern QUOTED_TITLE = Pattern.compile("\"([^\"]{2,120})\"|'([^']{2,120})'");

    private static final Pattern DEADLINE_CLAUSE = Pattern.compile(
            "\\b(?:deadline|due\\s*(?:date|at|by|on)?)\\s*(?:(?:of|for)\\s+(?:\"[^\"]+\"|'[^']+'|[^,;\\n]+?)\\s+)?(?:(?:to|at|on|by|is)\\b|=|:)?\\s*([^,;\\n]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DEADLINE_STOP = Pattern.compile(
            "(?i)^(.*?)(?:\\s+(?:and\\s+(?:form|assignment|link|url|description)|for\\s+(?:form|assignment|sec(?:tion)?|[A-Za-z]{2,6}\\s*\\d{3,4})|in\\s+sec(?:tion)?|link\\b|url\\b|https?://|description\\b|desc\\b|details\\b|body\\b)).*$");

    // Routine cancel/reschedule patterns
    private static final Pattern CANCEL_VERB = Pattern.compile(
            "\\b(cancel|call\\s+off)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern RESCHEDULE_VERB = Pattern.compile(
            "\\b(reschedule|move|shift)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern RECURRING_MARKER = Pattern.compile(
            "\\b(recurring|permanently|weekly|every\\s+(?:sun|mon|tue|tues|wed|wednes|thu|thur|thurs|fri|sat|satur)(?:day)?|all\\s+(?:sun|mon|tues|wednes|thurs|fri|satur)days)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final String DAY_TOKEN =
            "(?:SUNDAY|MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY|SUN|MON|TUES?|WED|THURS?|THU|FRI|SAT)";
    private static final Pattern ISO_DATE = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern DAY = Pattern.compile("\\b(" + DAY_TOKEN + ")\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern RELATIVE_DAY_WORD = Pattern.compile("\\b(today|tomorrow)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SUBJECT_CODE = Pattern.compile("\\b([A-Za-z]{2,6})[\\s-]*(\\d{3,4})\\b");
    private static final Pattern SECTION_HINT = Pattern.compile(
            "\\b(?:section|sec)\\s*[-:]?\\s*([A-Za-z0-9_-]+)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SECTION_ORDINAL = Pattern.compile(
            "\\b(first|1st|second|2nd|third|3rd|fourth|4th)\\s+sec(?:tion)?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TEACHER_HONORIFIC = Pattern.compile(
            "([A-Za-z][A-Za-z.\\s]{0,35}?)\\s+(?:ma'am|mam|madam|sir)(?:['’]s)?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TEACHER_TITLE = Pattern.compile(
            "\\b(?:dr\\.?|prof\\.?|teacher)\\s+([A-Za-z][A-Za-z.]{1,30})(?:['’]s)?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TEACHER_WITH = Pattern.compile(
            "\\b(?:with|by)\\s+([A-Za-z][A-Za-z.]+(?:\\s+[A-Za-z][A-Za-z.]+)?)(?:\\s+(?:sir|ma'am|mam|madam))?\\b",
            Pattern.CASE_INSENSITIVE);

    private static final String TIME_EXPR = "(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)";
    private static final Pattern FROM_TIME = Pattern.compile(
            "\\b(?:from|at)\\s+" + TIME_EXPR + "\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME_RANGE = Pattern.compile(
            "(?:\\bfrom\\s+)?" + TIME_EXPR + "\\s*(?:-|to|–|—)\\s*" + TIME_EXPR + "\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TO_TIME_RANGE = Pattern.compile(
            "\\bto\\s+(?:(?:" + DAY_TOKEN + ")\\s+(?:at\\s+)?)?" + TIME_EXPR
                    + "(?:\\s*(?:-|to|–|—)\\s*" + TIME_EXPR + ")?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TO_DAY = Pattern.compile(
            "\\bto\\s+(" + DAY_TOKEN + ")\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NEW_ROOM = Pattern.compile(
            "\\b(?:in\\s+)?(?:room|rm\\.?)\\s*[:#]?\\s*([A-Za-z0-9_-]+)\\b",
            Pattern.CASE_INSENSITIVE);

    // Creation helper patterns
    private static final Pattern LABELED_URL = Pattern.compile(
            "\\b(?:url|link)\\s*(?:is|to|as|=|:)?\\s*(\\S+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BARE_HTTP_URL = Pattern.compile("(https?://\\S+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DESCRIPTION_CLAUSE = Pattern.compile(
            "\\b(?:description|desc|details|body)\\s*(?:is|=|:|-)?\\s*([^;\\n]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern POLL_OPTIONS_CLAUSE = Pattern.compile(
            "\\b(?:options|choices|answers)\\s*(?:are|=|:|-)?\\s*(.+)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    // Deadline parsing patterns
    private static final Pattern ISO_DATETIME = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2})(?:[T\\s]+(?:at\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?))?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern RELATIVE_DAY_TIME = Pattern.compile(
            "^(today|tomorrow)(?:\\s+(?:at\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?))?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern WEEKDAY_TIME = Pattern.compile(
            "^(?:(next|this)\\s+)?(" + DAY_TOKEN + ")(?:\\s+(?:at\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?))?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MONTH_DAY_TIME = Pattern.compile(
            "^(?:(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)|(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(\\d{1,2})(?:st|nd|rd|th)?)(?:,?\\s*(\\d{4}))?(?:\\s+(?:at\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?))?$",
            Pattern.CASE_INSENSITIVE);

    public ParsedClassroomIntent parse(String prompt, Clock clock, ZoneId zone) {
        String text = prompt == null ? "" : prompt.trim();
        if (text.isEmpty()) {
            return ParsedClassroomIntent.question();
        }
        if (INTERROGATIVE_START.matcher(text).find()) {
            return ParsedClassroomIntent.question();
        }

        String normalized = stripPolitePrefix(text);
        if (normalized.isEmpty()) {
            return ParsedClassroomIntent.question();
        }

        // 1. Creation & notice-update actions
        Matcher noticeMatcher = CREATE_NOTICE_PATTERN.matcher(normalized);
        if (noticeMatcher.matches()) {
            return parseCreateNotice(normalized, noticeMatcher.group(1) != null, noticeMatcher.group(2));
        }

        Matcher updateNoticeMatcher = UPDATE_NOTICE_PATTERN.matcher(normalized);
        if (updateNoticeMatcher.matches()) {
            return parseUpdateNotice(updateNoticeMatcher.group(1), updateNoticeMatcher.group(2));
        }

        Matcher asgMatcher = CREATE_ASSIGNMENT_PATTERN.matcher(normalized);
        if (asgMatcher.matches()) {
            return parseCreateAssignment(normalized, asgMatcher.group(1) != null, asgMatcher.group(2), clock, zone);
        }

        Matcher formMatcher = CREATE_FORM_PATTERN.matcher(normalized);
        if (formMatcher.matches()) {
            return parseCreateForm(normalized, formMatcher.group(1), clock, zone);
        }

        Matcher pollMatcher = CREATE_POLL_PATTERN.matcher(normalized);
        if (pollMatcher.matches()) {
            return parseCreatePoll(normalized, pollMatcher.group(1), pollMatcher.group(2));
        }

        Matcher addSlotMatcher = ADD_ROUTINE_PATTERN.matcher(normalized);
        if (addSlotMatcher.matches()) {
            return parseAddRoutineSlot(normalized, addSlotMatcher.group(1), clock, zone);
        }

        // 2. Coursework batch updates
        if (isCourseworkIntent(normalized)) {
            return parseCourseworkBatch(normalized, clock, zone);
        }

        // 3. Routine cancel / reschedule
        if (CANCEL_VERB.matcher(normalized).find()) {
            return parseRoutineIntent(normalized, ClassroomIntentType.CANCEL_CLASS, clock, zone);
        }

        if (RESCHEDULE_VERB.matcher(normalized).find()) {
            return parseRoutineIntent(normalized, ClassroomIntentType.RESCHEDULE_CLASS, clock, zone);
        }

        return ParsedClassroomIntent.question();
    }

    private static String stripPolitePrefix(String text) {
        String stripped = POLITE_PREFIX.matcher(text).replaceFirst("").trim();
        return stripped.isEmpty() ? text : stripped;
    }

    // ---- Creation Parsers ----

    private ParsedClassroomIntent parseCreateNotice(String fullText, boolean pinnedPrefix, String tail) {
        String rest = tail == null ? "" : tail.trim();
        boolean pinned = pinnedPrefix
                || Pattern.compile("\\b(?:pinned|pin\\s+(?:it|this|notice))\\b", Pattern.CASE_INSENSITIVE).matcher(rest).find();
        List<String> sections = extractAllSectionHints(fullText);
        List<String> subjects = extractAllSubjectCodes(fullText);

        // Remove trailing metadata flags like "(pinned)" or "pin it"
        rest = rest.replaceAll("(?i)\\bpin\\s+(?:it|this|notice)\\b", "").trim();
        // Strip leading targeting like "for Section A:" before the actual colon
        rest = rest.replaceFirst("(?i)^(?:for|in)\\s+(?:sec(?:tion)?\\s*[-:]?\\s*[A-Za-z0-9_-]+(?:\\s*(?:,|and)\\s*(?:sec(?:tion)?\\s*[-:]?\\s*)?[A-Za-z0-9_-]+)*)\\s*[:\\-]?\\s*", "");
        rest = rest.replaceFirst("(?i)^(?:for|on)\\s+[A-Za-z]{2,6}[\\s-]*\\d{3,4}\\s*[:\\-]?\\s*", "");
        rest = rest.replaceFirst("^[:\\-]+\\s*", "").trim();
        rest = rest.replaceFirst("(?i)^(?:titled|called|named|about|saying|that)\\s+", "").trim();

        if (rest.isBlank()) {
            return ParsedClassroomIntent.clarify(
                    "What should the notice say? For example: Post notice: Lab Rescheduled: CSE 3201 lab moves to Room 304.");
        }

        String title;
        String body;

        Matcher leadQuote = Pattern.compile("^(?:\"([^\"]+)\"|'([^']+)')\\s*(?:[:\\-]+|(?:saying|body|details|description|with)\\s*:?)?\\s*(.*)$",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(rest);
        if (leadQuote.matches()) {
            title = (leadQuote.group(1) != null ? leadQuote.group(1) : leadQuote.group(2)).trim();
            body = leadQuote.group(3).trim();
            if (body.isBlank()) {
                body = title;
            }
        } else {
            int splitIdx = findSafeColonIndex(rest);
            if (splitIdx > 0 && splitIdx < rest.length() - 1) {
                title = rest.substring(0, splitIdx).trim();
                body = rest.substring(splitIdx + 1).trim();
            } else {
                int dashIdx = rest.indexOf(" - ");
                if (dashIdx > 0 && dashIdx < rest.length() - 3) {
                    title = rest.substring(0, dashIdx).trim();
                    body = rest.substring(dashIdx + 3).trim();
                } else {
                    body = rest;
                    title = deriveShortTitle(rest, 65);
                }
            }
        }

        title = stripQuotes(title);
        body = stripQuotes(body);
        if (title.isBlank()) {
            return ParsedClassroomIntent.clarify(
                    "Please provide a notice title and body, e.g.: Post notice: Exam Update: Quiz 2 is on Tuesday.");
        }

        return ParsedClassroomIntent.creation(
                ClassroomIntentType.CREATE_NOTICE,
                new CreateSpec(
                        truncate(title, 150),
                        body.isBlank() ? title : body,
                        pinned, false, null, null, List.of(), false, false,
                        sections, subjects, null, null, null, null, null));
    }

    private ParsedClassroomIntent parseUpdateNotice(String verb, String tail) {
        String rest = tail == null ? "" : tail.trim();
        rest = rest.replaceFirst("^[:\\-]+\\s*", "").trim();
        if (rest.isBlank()) {
            return ParsedClassroomIntent.clarify(
                    "Which notice should I update and what should the new text be? Example: Update notice 'Lab Update': Lab moved to Room B-308.");
        }

        boolean pinOp = "pin".equalsIgnoreCase(verb);
        boolean unpinOp = "unpin".equalsIgnoreCase(verb);
        if (pinOp || unpinOp) {
            String titleHint = stripQuotes(rest.replaceFirst("(?i)^(?:titled|called|named)\\s+", "").trim());
            if (titleHint.isBlank()) {
                return ParsedClassroomIntent.clarify("Which notice would you like to " + verb.toLowerCase(Locale.ROOT) + "?");
            }
            return ParsedClassroomIntent.creation(
                    ClassroomIntentType.UPDATE_NOTICE,
                    new CreateSpec(
                            truncate(titleHint, 150),
                            null,
                            pinOp,
                            unpinOp, // explicit unpin signal for UPDATE_NOTICE
                            null, null, List.of(), false, false,
                            List.of(), List.of(), null, null, null, null, null));
        }

        boolean explicitPin = Pattern.compile("\\bpin\\s+(?:it|this|notice)\\b|\\bpinned\\b", Pattern.CASE_INSENSITIVE).matcher(rest).find();
        boolean explicitUnpin = Pattern.compile("\\bunpin(?:ned)?\\b", Pattern.CASE_INSENSITIVE).matcher(rest).find();
        rest = rest.replaceAll("(?i)\\b(?:and\\s+)?(?:pin\\s+(?:it|this|notice)|unpin\\s+(?:it|this|notice)|unpinned|pinned)\\b", "").trim();
        rest = rest.replaceFirst("(?i)^(?:titled|called|named)\\s+", "").trim();

        String titleHint;
        String newBody = null;

        Matcher leadQuote = Pattern.compile("^(?:\"([^\"]+)\"|'([^']+)')\\s*(?:[:\\-]+|(?:to|body|text|saying|with)\\s*:?)?\\s*(.*)$",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(rest);
        if (leadQuote.matches()) {
            titleHint = (leadQuote.group(1) != null ? leadQuote.group(1) : leadQuote.group(2)).trim();
            String b = leadQuote.group(3).trim();
            if (!b.isBlank()) {
                newBody = b;
            }
        } else {
            int colon = findSafeColonIndex(rest);
            if (colon > 0 && colon < rest.length() - 1) {
                titleHint = rest.substring(0, colon).trim();
                newBody = rest.substring(colon + 1).trim();
            } else {
                Matcher toSplit = Pattern.compile("^(.+?)\\s+(?:body|text|to)\\s*[:\\-]?\\s+(.+)$",
                        Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(rest);
                if (toSplit.matches()) {
                    titleHint = toSplit.group(1).trim();
                    newBody = toSplit.group(2).trim();
                } else {
                    titleHint = rest;
                }
            }
        }

        titleHint = stripQuotes(titleHint);
        if (newBody != null) {
            newBody = stripQuotes(newBody.replaceFirst("(?i)^(?:body|text|to)\\s*[:\\-]?\\s*", "").trim());
            if (newBody.isBlank()) {
                newBody = null;
            }
        }
        if (titleHint.isBlank()) {
            return ParsedClassroomIntent.clarify(
                    "Please specify which notice to update and the new text. Example: Update notice 'Lab Update': New room is B-308.");
        }
        if (newBody == null && !explicitPin && !explicitUnpin) {
            return ParsedClassroomIntent.clarify(
                    "What should the updated text for notice '" + titleHint
                            + "' say? Example: Update notice '" + titleHint + "': New room is B-308.");
        }
        return ParsedClassroomIntent.creation(
                ClassroomIntentType.UPDATE_NOTICE,
                new CreateSpec(
                        truncate(titleHint, 150),
                        newBody,
                        explicitPin,
                        explicitUnpin,
                        null, null, List.of(), false, false,
                        List.of(), List.of(), null, null, null, null, null));
    }

    private ParsedClassroomIntent parseCreateAssignment(
            String fullText, boolean draftPrefix, String tail, Clock clock, ZoneId zone) {
        String rest = tail == null ? "" : tail.trim();
        boolean draft = draftPrefix || Pattern.compile("\\b(?:as\\s+a?\\s*)?draft\\b", Pattern.CASE_INSENSITIVE).matcher(rest).find();
        List<String> sections = extractAllSectionHints(fullText);
        List<String> subjects = extractAllSubjectCodes(fullText);

        // Extract URL if present
        UrlExtraction urlEx = extractCreationUrl(rest);
        if (urlEx.error() != null) {
            return ParsedClassroomIntent.clarify(urlEx.error());
        }
        String working = urlEx.remaining();

        // Extract deadline if present (date-only defaults to 23:59 for creation)
        DeadlineExtraction dlEx = extractCreationDeadline(working, clock, zone);
        if (dlEx.error() != null) {
            return ParsedClassroomIntent.clarify(dlEx.error());
        }
        working = dlEx.remaining();

        // Extract description if present
        DescriptionExtraction descEx = extractCreationDescription(working);
        working = descEx.remaining();

        String title = cleanCreationTitle(working, true);
        if (title.isBlank()) {
            return ParsedClassroomIntent.clarify(
                    "What should the assignment title be? Example: Add assignment: Lab 4 Report due Friday at 5pm link https://example.com/lab4");
        }

        return ParsedClassroomIntent.creation(
                ClassroomIntentType.CREATE_ASSIGNMENT,
                new CreateSpec(
                        truncate(title, 150),
                        descEx.description(),
                        false, draft, urlEx.url(), dlEx.deadline(), List.of(), false, false,
                        sections, subjects, null, null, null, null, null));
    }

    private ParsedClassroomIntent parseCreateForm(String fullText, String tail, Clock clock, ZoneId zone) {
        String rest = tail == null ? "" : tail.trim();
        List<String> sections = extractAllSectionHints(fullText);
        List<String> subjects = extractAllSubjectCodes(fullText);

        UrlExtraction urlEx = extractCreationUrl(rest);
        if (urlEx.error() != null) {
            return ParsedClassroomIntent.clarify(urlEx.error());
        }
        String working = urlEx.remaining();

        DeadlineExtraction dlEx = extractCreationDeadline(working, clock, zone);
        if (dlEx.error() != null) {
            return ParsedClassroomIntent.clarify(dlEx.error());
        }
        working = dlEx.remaining();

        DescriptionExtraction descEx = extractCreationDescription(working);
        working = descEx.remaining();

        String title = cleanCreationTitle(working, false);
        if (title.isBlank()) {
            return ParsedClassroomIntent.clarify(
                    "What should the form title be? Example: Add form: Viva Slot Form url https://forms.example/viva deadline Friday at 5pm");
        }
        if (urlEx.url() == null) {
            return ParsedClassroomIntent.clarify(
                    "Please provide a valid http:// or https:// URL for the form '" + title
                            + "' (for example: url https://forms.example/viva).");
        }

        return ParsedClassroomIntent.creation(
                ClassroomIntentType.CREATE_FORM,
                new CreateSpec(
                        truncate(title, 150),
                        descEx.description(),
                        false, false, urlEx.url(), dlEx.deadline(), List.of(), false, false,
                        sections, subjects, null, null, null, null, null));
    }

    private ParsedClassroomIntent parseCreatePoll(String fullText, String modePrefix, String tail) {
        String rest = tail == null ? "" : tail.trim();
        boolean anonymous = "anonymous".equalsIgnoreCase(modePrefix)
                || Pattern.compile("\\banonymous\\b", Pattern.CASE_INSENSITIVE).matcher(rest).find();
        boolean resultsAfterClose = Pattern.compile(
                "\\b(?:after\\s+close|when\\s+closed|until\\s+closed|hide\\s+results)\\b",
                Pattern.CASE_INSENSITIVE).matcher(rest).find();
        List<String> sections = extractAllSectionHints(fullText);
        List<String> subjects = extractAllSubjectCodes(fullText);

        List<String> options = new ArrayList<>();
        String questionPart = rest;
        Matcher optMatcher = POLL_OPTIONS_CLAUSE.matcher(rest);
        if (optMatcher.find()) {
            questionPart = rest.substring(0, optMatcher.start()).trim();
            String rawOptions = optMatcher.group(1).trim();
            // Strip trailing metadata tags like "for Section A" from the last option if clearly detached
            rawOptions = rawOptions.replaceAll("(?i)\\s+(?:for|in)\\s+sec(?:tion)?\\s*[-:]?\\s*[A-Za-z0-9_-]+\\s*$", "").trim();
            options = parsePollOptions(rawOptions);
        }

        questionPart = questionPart
                .replaceAll("(?i)\\b(?:anonymous|named|after\\s+close|when\\s+closed|until\\s+closed|hide\\s+results)\\b", "")
                .replaceAll("(?i)\\b(?:for|in)\\s+sec(?:tion)?\\s*[-:]?\\s*[A-Za-z0-9_-]+\\b", "")
                .replaceFirst("^[:\\-]+\\s*", "")
                .replaceFirst("(?i)^(?:titled|called|asking|about|with\\s+question|question)\\s*[:\\-]?\\s*", "")
                .replaceAll("[;,]+$", "")
                .trim();
        questionPart = stripQuotes(questionPart);

        if (questionPart.isBlank()) {
            return ParsedClassroomIntent.clarify(
                    "What question should the poll ask? Example: Create poll: Preferred makeup class slot? options: Sunday 2pm, Monday 3pm");
        }
        if (options.size() < 2) {
            return ParsedClassroomIntent.clarify(
                    "Please provide at least two poll options (for example: options: Yes, No).");
        }

        return ParsedClassroomIntent.creation(
                ClassroomIntentType.CREATE_POLL,
                new CreateSpec(
                        truncate(questionPart, 300),
                        null, false, false, null, null, List.copyOf(options),
                        anonymous, resultsAfterClose, sections, subjects,
                        null, null, null, null, null));
    }

    private ParsedClassroomIntent parseAddRoutineSlot(String fullText, String tail, Clock clock, ZoneId zone) {
        String text = (tail == null ? "" : tail).trim();
        if (text.isBlank()) {
            return ParsedClassroomIntent.clarify(
                    "Please include the subject code, section, day, time, and room. Example: Add class CSE3201 in Section A on Sunday 14:00-15:00 room 302");
        }

        String subjectCode = extractSubjectCode(fullText);
        List<String> sections = extractAllSectionHints(fullText);
        DayOfWeek day = extractDayOfWeek(fullText, clock, zone);
        String room = null;
        Matcher roomMatcher = NEW_ROOM.matcher(fullText);
        if (roomMatcher.find()) {
            room = roomMatcher.group(1).trim();
        }
        String teacherHint = extractTeacherHint(fullText);

        LocalTime startTime = null;
        LocalTime endTime = null;
        Matcher rangeMatcher = TIME_RANGE.matcher(text);
        if (rangeMatcher.find()) {
            startTime = parseTimeFlexible(rangeMatcher.group(1));
            endTime = parseTimeFlexible(rangeMatcher.group(2));
        } else {
            Matcher singleTime = FROM_TIME.matcher(text);
            if (singleTime.find()) {
                startTime = parseTimeFlexible(singleTime.group(1));
                if (startTime != null) {
                    endTime = startTime.plusMinutes(50);
                }
            }
        }

        if (subjectCode == null) {
            return ParsedClassroomIntent.clarify(
                    "Which subject code should I add to the routine? (for example: CSE3201)");
        }
        if (day == null) {
            return ParsedClassroomIntent.clarify(
                    "Which day should " + subjectCode + " be scheduled on? (for example: Sunday)");
        }
        if (startTime == null) {
            return ParsedClassroomIntent.clarify(
                    "What time should " + subjectCode + " be scheduled? (for example: 14:00-15:00 or 2pm-3pm)");
        }
        if (endTime != null && !endTime.isAfter(startTime)) {
            return ParsedClassroomIntent.clarify("The class end time must be after the start time.");
        }
        if (room == null) {
            return ParsedClassroomIntent.clarify(
                    "Which room should " + subjectCode + " be in? (for example: room 302)");
        }

        return ParsedClassroomIntent.creation(
                ClassroomIntentType.ADD_ROUTINE_SLOT,
                new CreateSpec(
                        subjectCode, null, false, false, null, null, List.of(), false, false,
                        sections, List.of(subjectCode), day, startTime, endTime, room, teacherHint));
    }

    // ---- Coursework Batch Update Parser ----

    private static boolean isCourseworkIntent(String text) {
        if (!COURSEWORK_VERB.matcher(text).find()) {
            return false;
        }
        if (CANCEL_VERB.matcher(text).find()) {
            return false;
        }
        if (COURSEWORK_KEYWORD.matcher(text).find()) {
            String lower = text.toLowerCase(Locale.ROOT);
            boolean mentionsClass = lower.contains("class")
                    || lower.contains("routine")
                    || lower.contains("slot");
            boolean mentionsCoursework = lower.contains("form")
                    || lower.contains("assignment")
                    || lower.contains("deadline")
                    || lower.contains("due")
                    || lower.contains("url")
                    || lower.contains("link");
            return mentionsCoursework && (!mentionsClass || lower.contains("assignment") || lower.contains("form"));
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
        } else if (Pattern.compile("\\bform\\b", Pattern.CASE_INSENSITIVE).matcher(text).find()) {
            wantsForm = true;
            formTitleHint = extractEntityTitleHint(text, FORM_TITLE_BEFORE);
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
        } else if (Pattern.compile("\\bassignment\\b", Pattern.CASE_INSENSITIVE).matcher(text).find()) {
            wantsAssignment = true;
            assignmentTitleHint = extractEntityTitleHint(text, ASSIGNMENT_TITLE_BEFORE);
        }

        // If neither "form" nor "assignment" appeared, still capture a title hint like "Extend deadline of 'Socket Lab' to Friday 5pm"
        String genericHint = null;
        if (!wantsForm && !wantsAssignment) {
            genericHint = extractTitleFromOfOrQuotes(text);
            if (genericHint != null) {
                formTitleHint = genericHint;
                assignmentTitleHint = genericHint;
            }
        }

        Instant deadlineInstant = null;
        Matcher deadlineMatcher = DEADLINE_CLAUSE.matcher(text);
        if (deadlineMatcher.find()) {
            String rawDeadline = stripTrailingPunctuation(deadlineMatcher.group(1).trim());
            Matcher stop = DEADLINE_STOP.matcher(rawDeadline);
            if (stop.matches()) {
                rawDeadline = stop.group(1).trim();
            }
            deadlineInstant = parseDeadline(rawDeadline, clock, zone, true);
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
                false, null, null, null, null, null, null, null, null, null, null,
                null);
    }

    // ---- Routine Cancel / Reschedule Parser ----

    private ParsedClassroomIntent parseRoutineIntent(
            String text, ClassroomIntentType intentType, Clock clock, ZoneId zone) {
        boolean recurring = RECURRING_MARKER.matcher(text).find();
        LocalDate today = LocalDate.now(clock.withZone(zone));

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
            dayOfWeek = parseDayToken(dayMatcher.group(1));
        }
        if (explicitDate == null && dayOfWeek == null) {
            Matcher relMatcher = RELATIVE_DAY_WORD.matcher(text);
            if (relMatcher.find()) {
                explicitDate = "tomorrow".equalsIgnoreCase(relMatcher.group(1)) ? today.plusDays(1) : today;
                dayOfWeek = explicitDate.getDayOfWeek();
            }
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
                newDay = parseDayToken(toDayMatcher.group(1));
            }
            Matcher toTimeMatcher = TO_TIME_RANGE.matcher(text);
            if (toTimeMatcher.find()) {
                newStart = parseTimeFlexible(toTimeMatcher.group(1));
                if (toTimeMatcher.group(2) != null) {
                    newEnd = parseTimeFlexible(toTimeMatcher.group(2));
                }
            }
            Matcher roomMatcher = NEW_ROOM.matcher(text);
            if (roomMatcher.find()) {
                newRoom = roomMatcher.group(1).trim();
            }
            if (newStart == null && newRoom == null && !(recurring && newDay != null)) {
                return ParsedClassroomIntent.clarify(
                        "What new time should this class be rescheduled to? (for example: 14:00 or 2:00 PM)");
            }
            if (newStart != null && newEnd != null && !newEnd.isAfter(newStart)) {
                return ParsedClassroomIntent.clarify("The rescheduled end time must be after the start time.");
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
                newRoom,
                null);
    }

    // ---- Creation Extraction Helpers ----

    private record UrlExtraction(String url, String remaining, String error) { }

    private static UrlExtraction extractCreationUrl(String text) {
        Matcher labeled = LABELED_URL.matcher(text);
        if (labeled.find()) {
            String candidate = stripTrailingPunctuation(labeled.group(1));
            if (!isValidHttpUrl(candidate)) {
                return new UrlExtraction(null, text, "Please provide a valid http:// or https:// URL.");
            }
            String rem = (text.substring(0, labeled.start()) + " " + text.substring(labeled.end())).trim();
            return new UrlExtraction(candidate, rem, null);
        }
        Matcher bare = BARE_HTTP_URL.matcher(text);
        if (bare.find()) {
            String candidate = stripTrailingPunctuation(bare.group(1));
            if (!isValidHttpUrl(candidate)) {
                return new UrlExtraction(null, text, "Please provide a valid http:// or https:// URL.");
            }
            String rem = (text.substring(0, bare.start()) + " " + text.substring(bare.end())).trim();
            return new UrlExtraction(candidate, rem, null);
        }
        return new UrlExtraction(null, text, null);
    }

    private record DeadlineExtraction(Instant deadline, String remaining, String error) { }

    private static DeadlineExtraction extractCreationDeadline(String text, Clock clock, ZoneId zone) {
        Matcher m = DEADLINE_CLAUSE.matcher(text);
        if (!m.find()) {
            return new DeadlineExtraction(null, text, null);
        }
        String raw = stripTrailingPunctuation(m.group(1).trim());
        int consumeEnd = m.end();
        Matcher stop = DEADLINE_STOP.matcher(raw);
        if (stop.matches()) {
            String trimmed = stop.group(1).trim();
            int offset = raw.indexOf(trimmed);
            consumeEnd = m.start(1) + offset + trimmed.length();
            raw = stripTrailingPunctuation(trimmed);
        }
        Instant parsed = parseDeadline(raw, clock, zone, false);
        if (parsed == null) {
            return new DeadlineExtraction(null, text,
                    "Could not parse deadline '" + raw + "'. Try e.g. 'due Friday at 5pm' or 'due 2026-12-15 23:59'.");
        }
        String rem = (text.substring(0, m.start()) + " " + text.substring(Math.min(consumeEnd, text.length()))).trim();
        return new DeadlineExtraction(parsed, rem, null);
    }

    private record DescriptionExtraction(String description, String remaining) { }

    private static DescriptionExtraction extractCreationDescription(String text) {
        Matcher m = DESCRIPTION_CLAUSE.matcher(text);
        if (!m.find()) {
            return new DescriptionExtraction(null, text);
        }
        String raw = m.group(1).trim();
        String cleaned = raw.replaceAll("(?i)\\s+(?:for|in)\\s+sec(?:tion)?\\s*[-:]?\\s*[A-Za-z0-9_-]+.*$", "").trim();
        String rem = (text.substring(0, m.start()) + " " + text.substring(m.end())).trim();
        return new DescriptionExtraction(cleaned.isBlank() ? null : stripQuotes(cleaned), rem);
    }

    private static String cleanCreationTitle(String raw, boolean stripDraft) {
        String s = raw == null ? "" : raw.trim();
        if (stripDraft) {
            s = s.replaceAll("(?i)\\b(?:as\\s+a?\\s*)?draft\\b", "");
        }
        // Strip trailing/inline section & subject metadata tags
        s = s.replaceAll("(?i)\\b(?:for|in)\\s+(?:sec(?:tion)?\\s*[-:]?\\s*[A-Za-z0-9_-]+(?:\\s*(?:,|and)\\s*(?:sec(?:tion)?\\s*[-:]?\\s*)?[A-Za-z0-9_-]+)*)\\b", "");
        s = s.replaceAll("(?i)\\b(?:(?:for|in|of)\\s+)?[A-Za-z]{2,6}[\\s-]*\\d{3,4}\\s*$", "");
        s = s.replaceAll("(?i)\\b(?:for|in|of)\\s+[A-Za-z]{2,6}[\\s-]*\\d{3,4}\\b", "");
        s = s.replaceFirst("^[:\\-]+\\s*", "");
        s = s.replaceFirst("(?i)^(?:titled|called|named|about|for|on)\\s*[:\\-]?\\s*", "");
        s = s.replaceAll("\\s{2,}", " ").replaceAll("[,;\\-]+$", "").replaceAll("\\b(?:and|with|at)$", "").trim();
        return stripQuotes(s);
    }

    private static List<String> parsePollOptions(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String[] parts;
        if (raw.contains("|")) {
            parts = raw.split("\\|");
        } else if (raw.contains(";")) {
            parts = raw.split(";");
        } else if (raw.contains(",")) {
            parts = raw.split(",");
        } else {
            parts = raw.split("(?i)\\s+\\bor\\b\\s+");
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String p : parts) {
            String cleaned = stripQuotes(p.trim().replaceAll("^[\\-*•]+\\s*", "").replaceAll("[.!?]+$", "").trim());
            if (!cleaned.isBlank()) {
                unique.add(truncate(cleaned, 200));
            }
        }
        return new ArrayList<>(unique);
    }

    private static int findSafeColonIndex(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != ':') continue;
            // Ignore http:// or https://
            if (i + 2 < text.length() && text.charAt(i + 1) == '/' && text.charAt(i + 2) == '/') continue;
            // Ignore times like 9:00 or 14:30
            if (i > 0 && i + 1 < text.length()
                    && Character.isDigit(text.charAt(i - 1))
                    && Character.isDigit(text.charAt(i + 1))) {
                continue;
            }
            return i;
        }
        return -1;
    }

    private static String deriveShortTitle(String body, int maxLen) {
        String clean = body.replaceAll("\\s+", " ").trim();
        int period = clean.indexOf('.');
        if (period > 5 && period <= maxLen) {
            return clean.substring(0, period).trim();
        }
        if (clean.length() <= maxLen) {
            return clean;
        }
        int space = clean.lastIndexOf(' ', maxLen);
        return (space > 15 ? clean.substring(0, space) : clean.substring(0, maxLen)).trim();
    }

    private static String stripQuotes(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.length() >= 2 && ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'")))) {
            return v.substring(1, v.length() - 1).trim();
        }
        return v;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max).trim();
    }

    // ---- Shared Field Extraction Helpers ----

    private static String extractEntityTitleHint(String text, Pattern beforePattern) {
        String fromOf = extractTitleFromOfOrQuotes(text);
        if (fromOf != null) {
            return fromOf;
        }
        Matcher m = beforePattern.matcher(text);
        if (m.find()) {
            return extractTitleHint(m.group(1), m.group(2), m.group(3));
        }
        return null;
    }

    private static String extractTitleFromOfOrQuotes(String text) {
        Matcher quoted = QUOTED_TITLE.matcher(text);
        if (quoted.find()) {
            String q = quoted.group(1) != null ? quoted.group(1) : quoted.group(2);
            if (q != null && !q.isBlank()) {
                return q.trim();
            }
        }
        Matcher of = TITLE_AFTER_OF.matcher(text);
        if (of.find()) {
            String candidate = extractTitleHint(of.group(1), of.group(2), of.group(3));
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }

    private static String extractTitleHint(String g1, String g2, String g3) {
        String raw = g1 != null ? g1 : (g2 != null ? g2 : g3);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if (g1 != null || g2 != null) {
            return raw.trim();
        }
        String[] words = raw.trim().split("\\s+");
        StringBuilder kept = new StringBuilder();
        for (String w : words) {
            String lower = w.toLowerCase(Locale.ROOT).replaceAll("['’]s$", "");
            if (!STOP_HINT_WORDS.contains(lower)) {
                if (!kept.isEmpty()) {
                    kept.append(' ');
                }
                kept.append(w.replaceAll("['’]s$", ""));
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
        Matcher with = TEACHER_WITH.matcher(text);
        if (with.find()) {
            String candidate = cleanTeacherHint(with.group(1));
            if (candidate != null && !candidate.matches("(?i)(?:section|sec|room|rm|url|link|deadline|options|a|an|the|class|slot)")) {
                return candidate;
            }
        }
        return null;
    }

    private static String cleanTeacherHint(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim()
                .replaceAll("(?i)^(?:(?:cancel|reschedule|move|shift|call\\s+off|add|create|schedule|of|for|by|with|the|on|in)\\s+)+", "")
                .replaceAll("['’]s$", "")
                .replaceAll("[.,!?]+$", "")
                .trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String[] parts = trimmed.split("\\s+");
        if (parts.length > 2) {
            trimmed = parts[parts.length - 1];
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String extractSubjectCode(String text) {
        List<String> codes = extractAllSubjectCodes(text);
        return codes.isEmpty() ? null : codes.get(0);
    }

    private static List<String> extractAllSubjectCodes(String text) {
        Set<String> codes = new LinkedHashSet<>();
        Matcher matcher = SUBJECT_CODE.matcher(text);
        while (matcher.find()) {
            String prefix = matcher.group(1).toUpperCase(Locale.ROOT);
            if (!NON_SUBJECT_PREFIXES.contains(prefix)) {
                codes.add(prefix + matcher.group(2));
            }
        }
        return new ArrayList<>(codes);
    }

    private static String extractSectionHint(String text) {
        List<String> hints = extractAllSectionHints(text);
        return hints.isEmpty() ? null : hints.get(0);
    }

    private static List<String> extractAllSectionHints(String text) {
        Set<String> hints = new LinkedHashSet<>();
        Matcher ord = SECTION_ORDINAL.matcher(text);
        while (ord.find()) {
            hints.add(switch (ord.group(1).toLowerCase(Locale.ROOT)) {
                case "first", "1st" -> "1";
                case "second", "2nd" -> "2";
                case "third", "3rd" -> "3";
                case "fourth", "4th" -> "4";
                default -> ord.group(1);
            });
        }
        Matcher matcher = SECTION_HINT.matcher(text);
        while (matcher.find()) {
            hints.add(matcher.group(1).trim());
        }
        if (hints.isEmpty() && Pattern.compile("\\bGeneral\\b", Pattern.CASE_INSENSITIVE).matcher(text).find()) {
            hints.add("General");
        }
        return new ArrayList<>(hints);
    }

    private static DayOfWeek extractDayOfWeek(String text, Clock clock, ZoneId zone) {
        Matcher iso = ISO_DATE.matcher(text);
        if (iso.find()) {
            try {
                return LocalDate.parse(iso.group(1)).getDayOfWeek();
            } catch (DateTimeParseException ignored) {
                // fall through
            }
        }
        Matcher day = DAY.matcher(text);
        if (day.find()) {
            return parseDayToken(day.group(1));
        }
        Matcher rel = RELATIVE_DAY_WORD.matcher(text);
        if (rel.find()) {
            LocalDate today = LocalDate.now(clock.withZone(zone));
            return ("tomorrow".equalsIgnoreCase(rel.group(1)) ? today.plusDays(1) : today).getDayOfWeek();
        }
        return null;
    }

    private static DayOfWeek parseDayToken(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "SUNDAY", "SUN" -> DayOfWeek.SUNDAY;
            case "MONDAY", "MON" -> DayOfWeek.MONDAY;
            case "TUESDAY", "TUE", "TUES" -> DayOfWeek.TUESDAY;
            case "WEDNESDAY", "WED" -> DayOfWeek.WEDNESDAY;
            case "THURSDAY", "THU", "THUR", "THURS" -> DayOfWeek.THURSDAY;
            case "FRIDAY", "FRI" -> DayOfWeek.FRIDAY;
            case "SATURDAY", "SAT" -> DayOfWeek.SATURDAY;
            default -> null;
        };
    }

    private static LocalTime extractFromTime(String text) {
        String beforeTo = text.replaceFirst("(?i)\\s+\\bto\\b.*$", "");
        Matcher matcher = FROM_TIME.matcher(beforeTo);
        if (matcher.find()) {
            return parseTimeFlexible(matcher.group(1));
        }
        return null;
    }

    private static Instant parseDeadline(String raw, Clock clock, ZoneId zone, boolean requireTime) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(zone));
        LocalTime defaultTime = LocalTime.of(23, 59);

        Matcher iso = ISO_DATETIME.matcher(raw);
        if (iso.matches()) {
            if (iso.group(2) == null && requireTime) {
                return null;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(iso.group(1));
            } catch (DateTimeParseException ex) {
                return null;
            }
            LocalTime time = iso.group(2) == null ? defaultTime : parseTimeFlexible(iso.group(2));
            if (time == null) {
                return null;
            }
            return ZonedDateTime.of(date, time, zone).toInstant();
        }

        Matcher rel = RELATIVE_DAY_TIME.matcher(raw);
        if (rel.matches()) {
            if (rel.group(2) == null && requireTime) {
                return null;
            }
            LocalTime time = rel.group(2) == null ? defaultTime : parseTimeFlexible(rel.group(2));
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
            if (week.group(3) == null && requireTime) {
                return null;
            }
            LocalTime time = week.group(3) == null ? defaultTime : parseTimeFlexible(week.group(3));
            if (time == null) {
                return null;
            }
            boolean forceNext = "next".equalsIgnoreCase(week.group(1));
            DayOfWeek targetDay = parseDayToken(week.group(2));
            if (targetDay == null) {
                return null;
            }
            LocalDate candidate = now.toLocalDate().with(
                    forceNext ? TemporalAdjusters.next(targetDay) : TemporalAdjusters.nextOrSame(targetDay));
            LocalDateTime candidateDt = LocalDateTime.of(candidate, time);
            if (!forceNext && candidate.equals(now.toLocalDate()) && !candidateDt.isAfter(now.toLocalDateTime())) {
                candidate = candidate.plusWeeks(1);
            }
            return ZonedDateTime.of(candidate, time, zone).toInstant();
        }

        Matcher md = MONTH_DAY_TIME.matcher(raw);
        if (md.matches()) {
            if (md.group(6) == null && requireTime) {
                return null;
            }
            int dayNum = Integer.parseInt(md.group(1) != null ? md.group(1) : md.group(4));
            Month month = parseMonthToken(md.group(2) != null ? md.group(2) : md.group(3));
            if (month == null) {
                return null;
            }
            int year = md.group(5) != null ? Integer.parseInt(md.group(5)) : now.getYear();
            LocalDate date;
            try {
                date = LocalDate.of(year, month, dayNum);
            } catch (java.time.DateTimeException ex) {
                return null;
            }
            if (md.group(5) == null && date.isBefore(now.toLocalDate())) {
                date = date.plusYears(1);
            }
            LocalTime time = md.group(6) == null ? defaultTime : parseTimeFlexible(md.group(6));
            if (time == null) {
                return null;
            }
            return ZonedDateTime.of(date, time, zone).toInstant();
        }

        return null;
    }

    private static Month parseMonthToken(String raw) {
        if (raw == null) return null;
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith("jan")) return Month.JANUARY;
        if (key.startsWith("feb")) return Month.FEBRUARY;
        if (key.startsWith("mar")) return Month.MARCH;
        if (key.startsWith("apr")) return Month.APRIL;
        if (key.startsWith("may")) return Month.MAY;
        if (key.startsWith("jun")) return Month.JUNE;
        if (key.startsWith("jul")) return Month.JULY;
        if (key.startsWith("aug")) return Month.AUGUST;
        if (key.startsWith("sep")) return Month.SEPTEMBER;
        if (key.startsWith("oct")) return Month.OCTOBER;
        if (key.startsWith("nov")) return Month.NOVEMBER;
        if (key.startsWith("dec")) return Month.DECEMBER;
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
