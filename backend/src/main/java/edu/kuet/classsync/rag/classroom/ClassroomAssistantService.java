package edu.kuet.classsync.rag.classroom;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.feed.ClassroomAssignmentResponse;
import edu.kuet.classsync.classroom.feed.ClassroomAuthorshipGuard;
import edu.kuet.classsync.classroom.feed.ClassroomCourseworkService;
import edu.kuet.classsync.classroom.feed.ClassroomFormResponse;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationResponse;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationService;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.common.exception.ServiceUnavailableException;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.rag.action.ActionStatus;
import edu.kuet.classsync.rag.action.AssistantAction;
import edu.kuet.classsync.rag.action.AssistantActionRepository;
import edu.kuet.classsync.rag.action.state.AssistantActionStateFactory;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ChatTurn;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomActionPreview;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomActionSummary;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomActionTransitionResponse;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomAskRequest;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomAssistantReply;
import edu.kuet.classsync.rag.classroom.ClassroomIntentParser.ClassroomIntentType;
import edu.kuet.classsync.rag.classroom.ClassroomIntentParser.ParsedClassroomIntent;
import edu.kuet.classsync.rag.dto.AssistantReply;
import edu.kuet.classsync.rag.dto.AssistantSource;
import edu.kuet.classsync.rag.llm.FallbackLlmClient;
import edu.kuet.classsync.rag.llm.LlmClient;
import edu.kuet.classsync.rag.retrieval.Document;
import edu.kuet.classsync.rag.retrieval.DocumentCollector;
import edu.kuet.classsync.rag.retrieval.KeywordRetriever;
import edu.kuet.classsync.rag.retrieval.ScoredDocument;
import edu.kuet.classsync.routine.dto.RoutineExceptionRequest;
import edu.kuet.classsync.routine.dto.RoutineExceptionResponse;
import edu.kuet.classsync.routine.dto.SectionRoutineSlotRequest;
import edu.kuet.classsync.routine.dto.TeacherConflict;
import edu.kuet.classsync.routine.entity.RoutineException;
import edu.kuet.classsync.routine.entity.RoutineExceptionType;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.history.RoutineChange;
import edu.kuet.classsync.routine.repository.RoutineExceptionRepository;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.routine.service.SectionRoutineService;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Classroom-scoped E14 AI assistant supporting grounded Q&A, teacher batch coursework previews/updates,
 * CR single-occurrence vs recurring routine cancel/reschedule, version-bound confirmation, idempotent retries,
 * durable undo/redo, and deduplicated post-commit notifications.
 */
@Service
public class ClassroomAssistantService {

    private static final Logger log = LoggerFactory.getLogger(ClassroomAssistantService.class);
    static final String CMD_COURSEWORK_BATCH = "CLASSROOM_COURSEWORK_BATCH";
    static final String CMD_ROUTINE_CHANGE = "CLASSROOM_ROUTINE_CHANGE";
    private static final String DEFAULT_ZONE = "Asia/Dhaka";
    private static final int SOURCE_LIMIT = 8;
    private static final DateTimeFormatter PREVIEW_DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z");
    private static final String SYSTEM_PROMPT = """
            Answer the user's question directly, accurately, and concisely in clean Markdown.
            Use a short heading (###) and bullet points for lists, deadlines, or schedules; bold key titles, times, and dates; never dump raw document prefixes like [ROUTINE], [NOTICE], or [ASSIGNMENT].
            Rules:
            1. If the user asks about this classroom's notices, assignments, forms, polls, routine, deadlines, or teachers, rely ONLY on the retrieved ClassSync classroom documents below and never fabricate classroom facts. If the requested classroom detail is not in the documents, say clearly that it was not found in this classroom.
            2. If the user asks a general question (e.g., today's day/date/time, study concepts, programming/academic help, greetings, or general advice), answer helpfully using the current date/time context and your general knowledge.
            """;

    // ---- Persisted JSON payload / version-snapshot / execution-result shapes ----

    record CourseworkItemSpec(
            String kind,
            Long id,
            String title,
            String beforeUrl,
            String afterUrl,
            boolean updateUrl,
            Instant beforeDueAt,
            Instant afterDueAt,
            boolean updateDueAt,
            String beforeDueFormatted,
            String afterDueFormatted) { }

    record CourseworkBatchPayload(String timeZone, List<CourseworkItemSpec> items) { }

    record CourseworkItemVersion(
            String kind,
            Long id,
            Instant updatedAt,
            String title,
            String url,
            Instant dueAt,
            String statusOrArchived) { }

    record CourseworkVersionSnapshot(List<CourseworkItemVersion> items) { }

    record RoutineChangePayload(
            String mode,
            boolean recurring,
            String actionKind,
            Long slotId,
            Long sectionId,
            String sectionName,
            String subjectCode,
            String subjectTitle,
            Long subjectId,
            Long teacherId,
            String teacherName,
            LocalDate targetDate,
            DayOfWeek beforeDay,
            LocalTime beforeStart,
            LocalTime beforeEnd,
            String beforeRoom,
            DayOfWeek afterDay,
            LocalTime afterStart,
            LocalTime afterEnd,
            String afterRoom,
            String timeZone) { }

    record RoutineSlotVersion(
            Long slotId,
            Instant updatedAt,
            Long sectionId,
            DayOfWeek day,
            LocalTime startTime,
            LocalTime endTime,
            String room,
            Long subjectId,
            Long teacherId) { }

    record RoutineExceptionVersion(
            boolean existed,
            Long exceptionId,
            Instant updatedAt,
            RoutineExceptionType type,
            LocalTime overrideStartTime,
            LocalTime overrideEndTime,
            String overrideRoom,
            Long overrideTeacherId,
            String note) { }

    record RoutineVersionSnapshot(RoutineSlotVersion slot, RoutineExceptionVersion exception) { }

    record StoredExecutionResult(
            String kind,
            Long e10ChangeId,
            Long e10Revision,
            Long createdExceptionId,
            String afterVersionSnapshotJson,
            Object outcome) { }

    private final CurrentUserProvider currentUser;
    private final ClassroomService classrooms;
    private final ClassroomAuthorshipGuard authorshipGuard;
    private final ClassroomCourseworkService courseworkService;
    private final SectionRoutineService routineService;
    private final RoutineSlotRepository slotRepository;
    private final RoutineExceptionRepository exceptionRepository;
    private final AssignmentRepository assignmentRepository;
    private final ClassFormRepository formRepository;
    private final AssistantActionRepository actionRepository;
    private final ClassroomNotificationService notificationService;
    private final DocumentCollector documentCollector;
    private final KeywordRetriever retriever;
    private final LlmClient llmClient;
    private final ClassroomIntentParser intentParser;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ClassroomAssistantService(
            CurrentUserProvider currentUser,
            ClassroomService classrooms,
            ClassroomAuthorshipGuard authorshipGuard,
            ClassroomCourseworkService courseworkService,
            SectionRoutineService routineService,
            RoutineSlotRepository slotRepository,
            RoutineExceptionRepository exceptionRepository,
            AssignmentRepository assignmentRepository,
            ClassFormRepository formRepository,
            AssistantActionRepository actionRepository,
            ClassroomNotificationService notificationService,
            DocumentCollector documentCollector,
            KeywordRetriever retriever,
            LlmClient llmClient,
            ClassroomIntentParser intentParser,
            ObjectMapper objectMapper,
            Clock clock) {
        this.currentUser = currentUser;
        this.classrooms = classrooms;
        this.authorshipGuard = authorshipGuard;
        this.courseworkService = courseworkService;
        this.routineService = routineService;
        this.slotRepository = slotRepository;
        this.exceptionRepository = exceptionRepository;
        this.assignmentRepository = assignmentRepository;
        this.formRepository = formRepository;
        this.actionRepository = actionRepository;
        this.notificationService = notificationService;
        this.documentCollector = documentCollector;
        this.retriever = retriever;
        this.llmClient = llmClient;
        this.intentParser = intentParser;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public ClassroomAssistantReply ask(Long roomId, ClassroomAskRequest request) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        ZoneId zone = parseTimeZone(request.timeZone());
        String prompt = request.prompt() == null ? "" : request.prompt().trim();
        ParsedClassroomIntent intent = intentParser.parse(prompt, clock, zone);

        List<ChatTurn> history = sanitizeHistory(request.history());

        if (intent.type() == ClassroomIntentType.QUESTION) {
            ClassroomAssistantReply schedule = datedSchedule(roomId, prompt, history, zone);
            return schedule != null ? schedule : answerQuestion(roomId, actor, prompt, history, zone);
        }
        if (intent.type() == ClassroomIntentType.CLARIFY) {
            return new ClassroomAssistantReply(AssistantReply.Type.CLARIFY, intent.clarification(), List.of(), null);
        }
        if (intent.type() == ClassroomIntentType.COURSEWORK_BATCH_UPDATE) {
            return prepareCourseworkBatch(roomId, actor, prompt, intent, zone);
        }
        return prepareRoutineChange(roomId, actor, prompt, intent, zone);
    }

    @Transactional
    public ClassroomActionTransitionResponse confirm(Long roomId, Long actionId, String expectedPreviewHash) {
        User user = currentUser.get();
        AssistantAction action = ownedAction(roomId, actionId, user);
        ClassroomMember actor = classrooms.requireMember(roomId);
        requireActionPrivilege(actor, action.getCommandType());

        if (expectedPreviewHash != null && !expectedPreviewHash.isBlank()
                && !Objects.equals(expectedPreviewHash.trim(), action.getPreviewHash())) {
            throw new ConflictException("Preview hash does not match the current proposal; please re-preview.");
        }

        if (action.getStatus() == ActionStatus.APPLIED) {
            StoredExecutionResult existing = fromJson(action.getResultJson(), StoredExecutionResult.class);
            ClassroomNotificationResponse existingNote = notificationService.findByDedupeKey(applyDedupeKey(action));
            return new ClassroomActionTransitionResponse(
                    action.getId(),
                    action.getStatus(),
                    action.getRevision(),
                    true,
                    existing == null ? null : existing.outcome(),
                    existingNote,
                    "Action already applied.");
        }
        if (action.getStatus() != ActionStatus.PENDING) {
            throw new ConflictException("Action is " + action.getStatus() + " and cannot be confirmed.");
        }

        if (CMD_COURSEWORK_BATCH.equals(action.getCommandType())) {
            return confirmCourseworkBatch(roomId, actor, action);
        }
        if (CMD_ROUTINE_CHANGE.equals(action.getCommandType())) {
            return confirmRoutineChange(roomId, actor, action);
        }
        throw new BadRequestException("Unsupported classroom action type: " + action.getCommandType());
    }

    @Transactional
    public ClassroomActionPreview repreview(Long roomId, Long actionId) {
        User user = currentUser.get();
        AssistantAction action = ownedAction(roomId, actionId, user);
        ClassroomMember actor = classrooms.requireMember(roomId);
        requireActionPrivilege(actor, action.getCommandType());
        if (action.getStatus() != ActionStatus.PENDING) {
            throw new ConflictException("Only PENDING actions can be re-previewed.");
        }

        if (CMD_COURSEWORK_BATCH.equals(action.getCommandType())) {
            CourseworkBatchPayload oldPayload = fromJson(action.getPayloadJson(), CourseworkBatchPayload.class);
            ZoneId zone = parseTimeZone(oldPayload.timeZone());
            List<CourseworkItemSpec> refreshedItems = new ArrayList<>();
            List<CourseworkItemVersion> refreshedVersions = new ArrayList<>();
            for (CourseworkItemSpec item : oldPayload.items()) {
                if ("FORM".equals(item.kind())) {
                    ClassForm form = formRepository.findByIdAndClassroomId(item.id(), roomId)
                            .orElseThrow(() -> new ConflictException("Form '" + item.title() + "' no longer exists."));
                    authorshipGuard.requireCanModify(roomId, form.getAuthor(), actor, "form");
                    if (form.isArchived()) {
                        throw new ConflictException("Form '" + form.getTitle() + "' is archived and cannot be edited.");
                    }
                    String targetUrl = item.updateUrl() ? item.afterUrl() : form.getUrl();
                    Instant targetDue = item.updateDueAt() ? item.afterDueAt() : form.getDeadline();
                    refreshedItems.add(new CourseworkItemSpec(
                            "FORM", form.getId(), form.getTitle(),
                            form.getUrl(), targetUrl, item.updateUrl(),
                            form.getDeadline(), targetDue, item.updateDueAt(),
                            formatInstant(form.getDeadline(), zone), formatInstant(targetDue, zone)));
                    refreshedVersions.add(snapshotForm(form));
                } else {
                    Assignment asg = assignmentRepository.findByIdAndClassroomId(item.id(), roomId)
                            .orElseThrow(() -> new ConflictException("Assignment '" + item.title() + "' no longer exists."));
                    authorshipGuard.requireCanModify(roomId, asg.getAuthor(), actor, "assignment");
                    if (asg.getStatus() == AssignmentStatus.CLOSED || asg.getStatus() == AssignmentStatus.ARCHIVED) {
                        throw new ConflictException("Assignment '" + asg.getTitle() + "' is " + asg.getStatus()
                                + " and cannot be edited.");
                    }
                    String targetUrl = item.updateUrl() ? item.afterUrl() : asg.getLink();
                    Instant targetDue = item.updateDueAt() ? item.afterDueAt() : asg.getDueAt();
                    refreshedItems.add(new CourseworkItemSpec(
                            "ASSIGNMENT", asg.getId(), asg.getTitle(),
                            asg.getLink(), targetUrl, item.updateUrl(),
                            asg.getDueAt(), targetDue, item.updateDueAt(),
                            formatInstant(asg.getDueAt(), zone), formatInstant(targetDue, zone)));
                    refreshedVersions.add(snapshotAssignment(asg));
                }
            }
            CourseworkBatchPayload refreshedPayload = new CourseworkBatchPayload(zone.getId(), List.copyOf(refreshedItems));
            CourseworkVersionSnapshot refreshedSnapshot = new CourseworkVersionSnapshot(List.copyOf(refreshedVersions));
            String payloadJson = toJson(refreshedPayload);
            String snapshotJson = toJson(refreshedSnapshot);
            String hash = sha256(CMD_COURSEWORK_BATCH + "|" + roomId + "|" + user.getId() + "|" + payloadJson + "|" + snapshotJson);
            action.setPayloadJson(payloadJson);
            action.setVersionSnapshotJson(snapshotJson);
            action.setPreviewHash(hash);
            action.bumpRevision();
            actionRepository.saveAndFlush(action);
            return toCourseworkPreview(action, refreshedPayload);
        }

        RoutineChangePayload oldPayload = fromJson(action.getPayloadJson(), RoutineChangePayload.class);
        RoutineSlot slot = slotRepository.findByIdAndClassroomId(oldPayload.slotId(), roomId)
                .orElseThrow(() -> new ConflictException("Routine slot no longer exists in this classroom."));
        List<String> warnings = new ArrayList<>();
        RoutineException existingEx = null;
        if (oldPayload.recurring()) {
            if ("RESCHEDULE".equals(oldPayload.actionKind())) {
                routineService.checkRecurringOverlap(roomId, slot.getSection().getId(), oldPayload.afterDay(),
                        oldPayload.afterStart(), oldPayload.afterEnd(), slot.getId());
                warnings.addAll(formatTeacherConflicts(routineService.previewTeacherConflicts(
                        roomId, slot.getId(), slot.getSection().getId(), oldPayload.afterDay(),
                        oldPayload.afterStart(), oldPayload.afterEnd(), slot.getTeacher())));
            }
        } else {
            if ("RESCHEDULE".equals(oldPayload.actionKind())) {
                routineService.checkSingleDateOverlap(roomId, slot.getSection().getId(), oldPayload.targetDate(),
                        oldPayload.afterStart(), oldPayload.afterEnd(), slot.getId());
                warnings.addAll(formatTeacherConflicts(routineService.previewTeacherConflicts(
                        roomId, slot.getId(), slot.getSection().getId(), oldPayload.targetDate().getDayOfWeek(),
                        oldPayload.afterStart(), oldPayload.afterEnd(), slot.getTeacher())));
            }
            existingEx = exceptionRepository.findBySlotIdAndExceptionDate(slot.getId(), oldPayload.targetDate()).orElse(null);
        }
        RoutineChangePayload refreshed = new RoutineChangePayload(
                oldPayload.mode(),
                oldPayload.recurring(),
                oldPayload.actionKind(),
                slot.getId(),
                slot.getSection().getId(),
                slot.getSection().getName(),
                slot.getSubject().getCode(),
                slot.getSubject().getTitle(),
                slot.getSubject().getId(),
                slot.getTeacher() == null ? null : slot.getTeacher().getId(),
                slot.getTeacher() == null ? null : slot.getTeacher().getName(),
                oldPayload.targetDate(),
                slot.getDay(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getRoom(),
                "RESCHEDULE".equals(oldPayload.actionKind()) ? oldPayload.afterDay() : slot.getDay(),
                "RESCHEDULE".equals(oldPayload.actionKind()) ? oldPayload.afterStart() : slot.getStartTime(),
                "RESCHEDULE".equals(oldPayload.actionKind()) ? oldPayload.afterEnd() : slot.getEndTime(),
                "RESCHEDULE".equals(oldPayload.actionKind()) ? oldPayload.afterRoom() : slot.getRoom(),
                oldPayload.timeZone());
        RoutineVersionSnapshot refreshedSnap = new RoutineVersionSnapshot(snapshotSlot(slot), snapshotException(existingEx));
        String payloadJson = toJson(refreshed);
        String snapshotJson = toJson(refreshedSnap);
        String hash = sha256(CMD_ROUTINE_CHANGE + "|" + roomId + "|" + user.getId() + "|" + payloadJson + "|" + snapshotJson);
        action.setPayloadJson(payloadJson);
        action.setVersionSnapshotJson(snapshotJson);
        action.setPreviewHash(hash);
        action.bumpRevision();
        actionRepository.saveAndFlush(action);
        return toRoutinePreview(action, refreshed, warnings);
    }

    @Transactional
    public ClassroomActionTransitionResponse cancel(Long roomId, Long actionId) {
        User user = currentUser.get();
        AssistantAction action = ownedAction(roomId, actionId, user);
        classrooms.requireMember(roomId);
        if (action.getStatus() == ActionStatus.CANCELLED) {
            return new ClassroomActionTransitionResponse(
                    action.getId(), action.getStatus(), action.getRevision(), true, null, null, "Action already cancelled.");
        }
        ActionStatus next = AssistantActionStateFactory.from(action.getStatus()).cancel();
        action.transitionTo(next);
        action.bumpRevision();
        actionRepository.saveAndFlush(action);
        return new ClassroomActionTransitionResponse(
                action.getId(), action.getStatus(), action.getRevision(), false, null, null, "Action cancelled.");
    }

    @Transactional
    public ClassroomActionTransitionResponse undo(Long roomId, Long actionId) {
        User user = currentUser.get();
        AssistantAction action = ownedAction(roomId, actionId, user);
        ClassroomMember actor = classrooms.requireMember(roomId);
        requireActionPrivilege(actor, action.getCommandType());

        if (action.getStatus() == ActionStatus.UNDONE) {
            return new ClassroomActionTransitionResponse(
                    action.getId(), action.getStatus(), action.getRevision(), true, null, null, "Action already undone.");
        }
        ActionStatus next = AssistantActionStateFactory.from(action.getStatus()).undo();

        if (CMD_COURSEWORK_BATCH.equals(action.getCommandType())) {
            return undoCourseworkBatch(roomId, actor, action, next);
        }
        if (CMD_ROUTINE_CHANGE.equals(action.getCommandType())) {
            return undoRoutineChange(roomId, actor, action, next);
        }
        throw new BadRequestException("Unsupported classroom action type: " + action.getCommandType());
    }

    @Transactional
    public ClassroomActionTransitionResponse redo(Long roomId, Long actionId) {
        User user = currentUser.get();
        AssistantAction action = ownedAction(roomId, actionId, user);
        ClassroomMember actor = classrooms.requireMember(roomId);
        requireActionPrivilege(actor, action.getCommandType());

        if (action.getStatus() != ActionStatus.UNDONE) {
            throw new ConflictException("Only UNDONE actions can be redone.");
        }

        if (CMD_COURSEWORK_BATCH.equals(action.getCommandType())) {
            return redoCourseworkBatch(roomId, actor, action);
        }
        if (CMD_ROUTINE_CHANGE.equals(action.getCommandType())) {
            return redoRoutineChange(roomId, actor, action);
        }
        throw new BadRequestException("Unsupported classroom action type: " + action.getCommandType());
    }

    @Transactional(readOnly = true)
    public List<ClassroomActionSummary> listActions(Long roomId, ActionStatus status) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        return actionRepository.findAllByClassroomIdAndCreatedByAndStatusOrderByCreatedAtDesc(
                        roomId, actor.getUser(), status).stream()
                .map(a -> new ClassroomActionSummary(
                        a.getId(),
                        a.getPrompt(),
                        a.getCommandType(),
                        a.getStatus(),
                        a.getPreviewHash(),
                        a.getRevision(),
                        a.getCreatedAt()))
                .toList();
    }

    // ---- Question Answering ----

    private static final java.util.regex.Pattern ROUTINE_KEYWORD_PATTERN = java.util.regex.Pattern.compile(
            "(?is).*\\b(schedule|routine|classes|timetable)\\b.*");
    private static final java.util.regex.Pattern DAY_NAME_PATTERN = java.util.regex.Pattern.compile(
            "\\b(sunday|monday|tuesday|wednesday|thursday|friday|saturday)\\b",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern SECTION_PREFIX_PATTERN = java.util.regex.Pattern.compile(
            "\\bsec(?:tion)?\\s*[-:]?\\s*([a-z0-9]+)\\b",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern SECTION_ORDINAL_PATTERN = java.util.regex.Pattern.compile(
            "\\b(first|1st|second|2nd|third|3rd|fourth|4th|fifth|5th)\\s+sec(?:tion)?\\b",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern SECTION_SUFFIX_PATTERN = java.util.regex.Pattern.compile(
            "\\b([a-z0-9]+)\\s+sec(?:tion)?\\b",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern STANDALONE_SECTION_FOLLOWUP = java.util.regex.Pattern.compile(
            "^(?:(?:what\\s+about|how\\s+about|and|for|only|show|just|in)\\s+)*(?:sec(?:tion)?\\s*[-:]?\\s*)?([a-z]|[1-9]|first|1st|second|2nd|third|3rd|fourth|4th|general)\\s*[?.!]*$",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern STANDALONE_DAY_FOLLOWUP = java.util.regex.Pattern.compile(
            "^(?:(?:what\\s+about|how\\s+about|and|for|on|show|just)\\s+)*(today|tomorrow|sunday|monday|tuesday|wednesday|thursday|friday|saturday)\\s*[?.!]*$",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern ALL_SECTIONS_PATTERN = java.util.regex.Pattern.compile(
            "(?is).*\\b(all\\s+sections?|every\\s+section)\\b.*");

    private ClassroomAssistantReply datedSchedule(Long roomId, String prompt, List<ChatTurn> history, ZoneId zone) {
        String question = prompt.toLowerCase(Locale.ROOT).trim();
        List<ClassSection> allSections = classrooms.listSections(roomId);
        LocalDate today = LocalDate.now(clock.withZone(zone));

        boolean mentionsRoutine = ROUTINE_KEYWORD_PATTERN.matcher(question).matches();
        String explicitSectionToken = extractSectionToken(prompt, false);
        LocalDate targetDate = extractTargetDate(question, today);
        boolean wantsAllSections = ALL_SECTIONS_PATTERN.matcher(question).matches();

        // Check if this is a short follow-up referencing a previous routine turn (e.g., "routine sunday" -> "Section B")
        boolean inheritedRoutineContext = false;
        if (!mentionsRoutine && !history.isEmpty()) {
            String followupSection = explicitSectionToken != null ? explicitSectionToken : extractSectionToken(prompt, true);
            boolean isSectionFollowup = followupSection != null
                    && (STANDALONE_SECTION_FOLLOWUP.matcher(question).matches()
                        || question.matches("(?is)^(?:(?:what\\s+about|how\\s+about|and|for|only|show|just|in)\\s+)*sec(?:tion)?\\s*[-:]?\\s*[a-z0-9]+\\s*[?.!]*$"));
            boolean isDayFollowup = targetDate != null && STANDALONE_DAY_FOLLOWUP.matcher(question).matches();
            boolean isAllFollowup = wantsAllSections && question.split("\\s+").length <= 5;

            if (isSectionFollowup || isDayFollowup || isAllFollowup) {
                RoutineContext prev = findPreviousRoutineContext(history, allSections, today);
                if (prev != null) {
                    inheritedRoutineContext = true;
                    mentionsRoutine = true;
                    if (isSectionFollowup && explicitSectionToken == null) {
                        explicitSectionToken = followupSection;
                    }
                    if (targetDate == null) {
                        targetDate = prev.targetDate();
                    }
                    if (explicitSectionToken == null && !wantsAllSections && prev.sectionToken() != null) {
                        explicitSectionToken = prev.sectionToken();
                    }
                }
            }
        }

        if (!mentionsRoutine) {
            return null;
        }

        Long sectionId = null;
        if (explicitSectionToken != null && !wantsAllSections) {
            var matched = resolveSectionByToken(allSections, explicitSectionToken);
            if (matched.isEmpty()) {
                return clarify("Which classroom section do you mean? Available sections: "
                        + allSections.stream().map(ClassSection::getName).collect(Collectors.joining(", ")));
            }
            sectionId = matched.get().getId();
        }

        if (targetDate != null) {
            DayOfWeek day = targetDate.getDayOfWeek();
            if (sectionId == null && allSections.size() > 1) {
                return allSectionsDayRoutine(roomId, allSections, targetDate, day);
            }
            var routine = routineService.getSectionRoutine(roomId, sectionId, targetDate);
            var slots = routine.days().stream().filter(group -> group.day() == day)
                    .flatMap(group -> group.slots().stream()).filter(slot -> !slot.cancelled()).toList();
            String heading = routine.sectionName() + " - " + day + ", " + targetDate;
            String answer = formatDaySlots(slots);
            return new ClassroomAssistantReply(AssistantReply.Type.ANSWER,
                    "### " + heading + "\n" + (slots.isEmpty() ? "No classes scheduled." : answer),
                    List.of(new AssistantSource(Document.SourceType.ROUTINE, routine.sectionId(), heading)), null);
        }

        if (sectionId != null || inheritedRoutineContext || isGeneralRoutineQuery(question)) {
            if (wantsAllSections && allSections.size() > 1) {
                StringBuilder out = new StringBuilder("### All Sections Weekly Routine\n");
                List<AssistantSource> sources = new ArrayList<>();
                boolean any = false;
                for (ClassSection sec : allSections) {
                    var routine = routineService.getSectionRoutine(roomId, sec.getId(), null);
                    if (routine.days().isEmpty()) continue;
                    any = true;
                    out.append("\n#### ").append(routine.sectionName()).append("\n");
                    appendWeeklyDays(out, routine.days());
                    sources.add(new AssistantSource(Document.SourceType.ROUTINE, routine.sectionId(), routine.sectionName() + " routine"));
                }
                if (!any) {
                    out.append("\nNo classes scheduled across any section.");
                }
                return new ClassroomAssistantReply(AssistantReply.Type.ANSWER, out.toString().trim(), sources, null);
            }
            var routine = routineService.getSectionRoutine(roomId, sectionId, null);
            StringBuilder out = new StringBuilder("### ").append(routine.sectionName()).append(" Routine\n");
            if (routine.days().isEmpty()) {
                out.append("No classes scheduled.");
            } else {
                appendWeeklyDays(out, routine.days());
            }
            return new ClassroomAssistantReply(AssistantReply.Type.ANSWER, out.toString().trim(),
                    List.of(new AssistantSource(Document.SourceType.ROUTINE, routine.sectionId(), routine.sectionName() + " routine")), null);
        }
        return null;
    }

    private ClassroomAssistantReply allSectionsDayRoutine(
            Long roomId, List<ClassSection> allSections, LocalDate targetDate, DayOfWeek day) {
        String heading = "All Sections - " + day + ", " + targetDate;
        StringBuilder out = new StringBuilder("### ").append(heading).append("\n");
        List<AssistantSource> sources = new ArrayList<>();
        boolean anySlots = false;
        for (ClassSection sec : allSections) {
            var routine = routineService.getSectionRoutine(roomId, sec.getId(), targetDate);
            var slots = routine.days().stream().filter(group -> group.day() == day)
                    .flatMap(group -> group.slots().stream()).filter(slot -> !slot.cancelled()).toList();
            if (!slots.isEmpty()) {
                anySlots = true;
                out.append("\n**").append(routine.sectionName()).append("**\n")
                        .append(formatDaySlots(slots)).append("\n");
                sources.add(new AssistantSource(
                        Document.SourceType.ROUTINE, routine.sectionId(),
                        routine.sectionName() + " - " + day + ", " + targetDate));
            }
        }
        if (!anySlots) {
            out.append("\nNo classes scheduled for any section on ").append(day).append(", ").append(targetDate).append('.');
        }
        return new ClassroomAssistantReply(AssistantReply.Type.ANSWER, out.toString().trim(), sources, null);
    }

    private static String formatDaySlots(List<edu.kuet.classsync.routine.dto.SectionRoutineSlotResponse> slots) {
        return slots.stream().map(slot -> "- " + slot.start() + "-" + slot.end() + " **"
                + slot.subject().code() + "** " + slot.subject().title() + " · Rm " + slot.room()
                + (slot.teacher() == null ? "" : " · " + slot.teacher().name()))
                .collect(Collectors.joining("\n"));
    }

    private static void appendWeeklyDays(StringBuilder out, List<edu.kuet.classsync.routine.dto.SectionRoutineResponse.DayGroup> days) {
        for (var group : days) {
            out.append("\n**").append(group.day()).append("**\n");
            for (var slot : group.slots()) {
                out.append("- ").append(slot.start()).append("-").append(slot.end())
                        .append(" **").append(slot.subject().code()).append("** ")
                        .append(slot.subject().title()).append(" · Rm ").append(slot.room());
                if (slot.teacher() != null) {
                    out.append(" · ").append(slot.teacher().name());
                }
                out.append("\n");
            }
        }
    }

    private record RoutineContext(LocalDate targetDate, String sectionToken) { }

    private static RoutineContext findPreviousRoutineContext(
            List<ChatTurn> history, List<ClassSection> allSections, LocalDate today) {
        LocalDate foundDate = null;
        String foundSection = null;
        boolean sawRoutine = false;
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatTurn turn = history.get(i);
            String content = turn.content() == null ? "" : turn.content();
            String lower = content.toLowerCase(Locale.ROOT);
            boolean isUser = "user".equalsIgnoreCase(turn.role());

            if (isUser) {
                if (foundDate == null) {
                    foundDate = extractTargetDate(lower, today);
                }
                if (foundSection == null && !ALL_SECTIONS_PATTERN.matcher(lower).matches()) {
                    String tok = extractSectionToken(content, STANDALONE_SECTION_FOLLOWUP.matcher(lower.trim()).matches());
                    if (tok != null && resolveSectionByToken(allSections, tok).isPresent()) {
                        foundSection = tok;
                    }
                }
                if (ROUTINE_KEYWORD_PATTERN.matcher(lower).matches()) {
                    sawRoutine = true;
                    break;
                }
            } else {
                if (lower.contains("routine") || lower.contains("all sections - ")
                        || DAY_NAME_PATTERN.matcher(lower).find() && lower.contains("rm ")) {
                    sawRoutine = true;
                    if (foundDate == null) {
                        foundDate = extractTargetDate(lower, today);
                    }
                }
            }
        }
        return sawRoutine ? new RoutineContext(foundDate, foundSection) : null;
    }

    private static LocalDate extractTargetDate(String lowerQuestion, LocalDate today) {
        if (lowerQuestion.matches("(?s).*\\btomorrow\\b.*")) {
            return today.plusDays(1);
        }
        if (lowerQuestion.matches("(?s).*\\btoday\\b.*")) {
            return today;
        }
        var dayMatcher = DAY_NAME_PATTERN.matcher(lowerQuestion);
        if (dayMatcher.find()) {
            DayOfWeek requestedDay = DayOfWeek.valueOf(dayMatcher.group(1).toUpperCase(Locale.ROOT));
            return today.with(TemporalAdjusters.nextOrSame(requestedDay));
        }
        return null;
    }

    private static String extractSectionToken(String text, boolean allowStandalone) {
        if (text == null || text.isBlank()) {
            return null;
        }
        var ord = SECTION_ORDINAL_PATTERN.matcher(text);
        if (ord.find()) {
            return normalizeOrdinalToken(ord.group(1));
        }
        var pref = SECTION_PREFIX_PATTERN.matcher(text);
        if (pref.find()) {
            return normalizeOrdinalToken(pref.group(1));
        }
        var suf = SECTION_SUFFIX_PATTERN.matcher(text);
        if (suf.find()) {
            String rawCandidate = suf.group(1).trim();
            String candidate = rawCandidate.toLowerCase(Locale.ROOT);
            boolean isArticleA = "a".equals(rawCandidate);
            if (!isArticleA && !Set.of("all", "every", "each", "my", "our", "this", "that", "the", "new", "which", "any", "what", "which").contains(candidate)) {
                return normalizeOrdinalToken(rawCandidate);
            }
        }
        if (allowStandalone) {
            var standalone = STANDALONE_SECTION_FOLLOWUP.matcher(text.trim());
            if (standalone.matches()) {
                return normalizeOrdinalToken(standalone.group(1));
            }
        }
        return null;
    }

    private static String normalizeOrdinalToken(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "first", "1st" -> "1";
            case "second", "2nd" -> "2";
            case "third", "3rd" -> "3";
            case "fourth", "4th" -> "4";
            case "fifth", "5th" -> "5";
            default -> raw.trim();
        };
    }

    static java.util.Optional<ClassSection> resolveSectionByToken(List<ClassSection> sections, String rawToken) {
        if (rawToken == null || rawToken.isBlank() || sections == null || sections.isEmpty()) {
            return java.util.Optional.empty();
        }
        String token = normalizeOrdinalToken(rawToken);
        // 1. Direct exact match against full name or stripped core ("SEC - A" -> "A")
        for (ClassSection s : sections) {
            String core = sectionCoreName(s.getName());
            if (s.getName().equalsIgnoreCase(token) || core.equalsIgnoreCase(token)) {
                return java.util.Optional.of(s);
            }
        }
        // 2. Equivalence between numeric and alphabetic labels: "1" <-> "A", "2" <-> "B", ...
        String equivalent = equivalentSectionToken(token);
        if (equivalent != null) {
            for (ClassSection s : sections) {
                String core = sectionCoreName(s.getName());
                if (core.equalsIgnoreCase(equivalent)) {
                    return java.util.Optional.of(s);
                }
            }
        }
        return java.util.Optional.empty();
    }

    private static String sectionCoreName(String name) {
        if (name == null) return "";
        return name.replaceFirst("(?i)^sec(?:tion)?\\s*[-:]?\\s*", "").trim();
    }

    private static String equivalentSectionToken(String token) {
        if (token == null || token.isBlank()) return null;
        String clean = token.trim().toUpperCase(Locale.ROOT);
        if (clean.length() == 1 && clean.charAt(0) >= 'A' && clean.charAt(0) <= 'Z') {
            return String.valueOf((clean.charAt(0) - 'A') + 1);
        }
        try {
            int n = Integer.parseInt(clean);
            if (n >= 1 && n <= 26) {
                return String.valueOf((char) ('A' + n - 1));
            }
        } catch (NumberFormatException ignored) {
            // not numeric
        }
        return null;
    }

    private static String describeSectionAliases(List<ClassSection> sections) {
        if (sections == null || sections.isEmpty()) return "None";
        return sections.stream().map(s -> {
            String core = sectionCoreName(s.getName());
            String eq = equivalentSectionToken(core);
            if (eq == null) return s.getName();
            return s.getName() + " (aliases: Section " + core + ", Section " + eq + ")";
        }).collect(Collectors.joining("; "));
    }

    private static List<ChatTurn> sanitizeHistory(List<ChatTurn> raw) {
        if (raw == null || raw.isEmpty()) return List.of();
        List<ChatTurn> cleaned = new ArrayList<>();
        int start = Math.max(0, raw.size() - 10);
        for (int i = start; i < raw.size(); i++) {
            ChatTurn t = raw.get(i);
            if (t == null || t.content() == null || t.content().isBlank()) continue;
            String role = "assistant".equalsIgnoreCase(t.role()) ? "assistant" : "user";
            String content = t.content().trim();
            if (content.length() > 800) content = content.substring(0, 800) + "...";
            cleaned.add(new ChatTurn(role, content));
        }
        return List.copyOf(cleaned);
    }

    private static boolean isGeneralRoutineQuery(String question) {
        if (question.matches("(?s).*\\b[a-z]{2,6}\\s*[-]?\\s*\\d{3,4}\\b.*")) {
            return false;
        }
        if (question.matches("(?s).*\\b(who|which\\s+room|where|teacher|sir|ma'am|mam|dr\\.?|prof\\.?)\\b.*")) {
            return false;
        }
        return true;
    }

    private ClassroomAssistantReply answerQuestion(
            Long roomId, ClassroomMember actor, String prompt, List<ChatTurn> history, ZoneId zone) {
        User viewer = actor.getUser();
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(zone));
        ClassroomAssistantReply directDate = dateTimeAnswer(prompt, now);
        if (directDate != null && llmClient instanceof FallbackLlmClient) {
            return directDate;
        }

        List<ClassSection> allSections = classrooms.listSections(roomId);
        List<Document> docs = documentCollector.collectForClassroom(roomId, viewer);
        String retrievalQuery = buildContextualRetrievalQuery(prompt, history, allSections);
        List<ScoredDocument> matches = retriever.topInDocuments(retrievalQuery, docs, SOURCE_LIMIT);
        if (matches.isEmpty() && isBroadOverviewQuery(retrievalQuery)) {
            matches = docs.stream()
                    .limit(SOURCE_LIMIT)
                    .map(d -> new ScoredDocument(d, 0.5))
                    .toList();
        }
        String context = matches.stream()
                .map(m -> "- [" + m.document().sourceType() + "] " + m.document().title() + ": " + m.document().text())
                .collect(Collectors.joining("\n"));
        String historyBlock = formatHistoryForPrompt(history);
        String currentDateLine = "Classroom: " + actor.getRoom().getName()
                + "\nClassroom sections: " + describeSectionAliases(allSections)
                + "\nCurrent date/time: " + now.getDayOfWeek() + ", "
                + now.toLocalDate() + " " + now.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
                + " (" + zone.getId() + ")"
                + (historyBlock.isBlank() ? "" : "\nRecent conversation:\n" + historyBlock)
                + "\nRetrieved documents:\n"
                + (context.isBlank() ? "(No matching classroom documents found for this query.)" : context);
        String fullSystemPrompt = SYSTEM_PROMPT + currentDateLine;

        String answer;
        if (matches.isEmpty() && llmClient instanceof FallbackLlmClient) {
            answer = "I could not find matching information in this classroom's notices, coursework, polls, or routine.";
        } else {
            try {
                answer = llmClient.complete(fullSystemPrompt, prompt);
            } catch (ServiceUnavailableException ex) {
                log.warn("External LLM call failed for classroom {}, falling back to deterministic summary: {}", roomId, ex.getMessage());
                if (directDate != null) {
                    return directDate;
                }
                answer = matches.isEmpty()
                        ? "The AI model is temporarily unavailable and no matching classroom documents were found."
                        : new FallbackLlmClient().complete(fullSystemPrompt, prompt);
            }
        }
        List<AssistantSource> sources = matches.stream()
                .map(m -> new AssistantSource(m.document().sourceType(), m.document().sourceId(), m.document().title()))
                .toList();
        return new ClassroomAssistantReply(AssistantReply.Type.ANSWER, answer, sources, null);
    }

    private static String buildContextualRetrievalQuery(
            String prompt, List<ChatTurn> history, List<ClassSection> allSections) {
        StringBuilder q = new StringBuilder(prompt == null ? "" : prompt);
        String secTok = extractSectionToken(prompt, true);
        if (secTok != null) {
            resolveSectionByToken(allSections, secTok).ifPresent(sec -> q.append(' ').append(sec.getName()));
        }
        if (!history.isEmpty()) {
            String lower = (prompt == null ? "" : prompt).toLowerCase(Locale.ROOT).trim();
            int wordCount = lower.isBlank() ? 0 : lower.split("\\s+").length;
            boolean looksLikeFollowup = wordCount <= 6
                    || lower.matches("(?s).*\\b(it|its|that|this|they|them|those|same|also|more|about\\s+it|what\\s+about|how\\s+about|and\\s+section|and\\s+sec)\\b.*");
            if (looksLikeFollowup) {
                for (int i = history.size() - 1; i >= 0; i--) {
                    if ("user".equalsIgnoreCase(history.get(i).role())) {
                        q.append(' ').append(history.get(i).content());
                        break;
                    }
                }
            }
        }
        return q.toString().trim();
    }

    private static String formatHistoryForPrompt(List<ChatTurn> history) {
        if (history == null || history.isEmpty()) return "";
        return history.stream()
                .map(t -> ("assistant".equalsIgnoreCase(t.role()) ? "Assistant: " : "User: ")
                        + t.content().replaceAll("\\s+", " ").trim())
                .collect(Collectors.joining("\n"));
    }

    private static ClassroomAssistantReply dateTimeAnswer(String prompt, ZonedDateTime now) {
        String q = prompt == null ? "" : prompt.toLowerCase(Locale.ROOT).trim();
        if (q.matches("(?s).*\\b(schedule|routine|classes|timetable|assignment|assignments|notice|notices|form|forms|poll|polls|exam|quiz)\\b.*")) {
            return null;
        }
        if (q.matches("(?s).*\\b(what\\s+day\\s+is\\s+(?:it|today)|which\\s+day\\s+is\\s+(?:it|today)|today'?s?\\s+day|what\\s+is\\s+today|what\\s+date\\s+is\\s+(?:it|today)|today'?s?\\s+date|current\\s+date|what\\s+time\\s+is\\s+it|current\\s+time)\\b.*")) {
            String formatted = "Today is **" + now.getDayOfWeek() + ", " + now.toLocalDate()
                    + "** (current time: **" + now.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
                    + " " + now.getZone().getId() + "**).";
            return new ClassroomAssistantReply(AssistantReply.Type.ANSWER, formatted, List.of(), null);
        }
        return null;
    }

    private static boolean isBroadOverviewQuery(String prompt) {
        String q = prompt == null ? "" : prompt.toLowerCase(Locale.ROOT);
        return q.matches("(?s).*\\b(summary|summarize|overview|everything|upcoming|deadlines?|pending|coursework|updates?|recent|latest|all)\\b.*");
    }

    // ---- Coursework Batch Prepare / Confirm / Undo / Redo ----

    private ClassroomAssistantReply prepareCourseworkBatch(
            Long roomId, ClassroomMember actor, String prompt, ParsedClassroomIntent intent, ZoneId zone) {
        if (actor.getRole() != RoleName.TEACHER && actor.getRole() != RoleName.CR) {
            return new ClassroomAssistantReply(
                    AssistantReply.Type.ANSWER,
                    "Only classroom teachers or CRs can update classroom coursework.",
                    List.of(), null);
        }

        List<CourseworkItemSpec> specs = new ArrayList<>();
        List<CourseworkItemVersion> versions = new ArrayList<>();

        if (intent.genericDeadlineUpdate()) {
            List<ClassForm> myForms = editableForms(roomId, actor, null);
            List<Assignment> myAsgs = editableAssignments(roomId, actor, null);
            int total = myForms.size() + myAsgs.size();
            if (total == 0) {
                return clarify("No editable forms or assignments owned by you were found in this classroom.");
            }
            if (total > 1) {
                return clarify("Which item's deadline should I update? Please mention the form or assignment title. Editable items: "
                        + describeCourseworkCandidates(myForms, myAsgs));
            }
            if (myForms.size() == 1) {
                addFormSpec(myForms.get(0), null, false, intent.deadlineInstant(), true, zone, specs, versions);
            } else {
                addAssignmentSpec(myAsgs.get(0), null, false, intent.deadlineInstant(), true, zone, specs, versions);
            }
        } else {
            if (intent.wantsFormUpdate()) {
                List<ClassForm> candidates = editableForms(roomId, actor, intent.formTitleHint());
                if (candidates.isEmpty()) {
                    return clarify("No editable form matching your request was found under your authorship in this classroom.");
                }
                if (candidates.size() > 1) {
                    return clarify("Multiple editable forms match your request ("
                            + candidates.stream().map(ClassForm::getTitle).collect(Collectors.joining(", "))
                            + "). Please specify the form title.");
                }
                ClassForm form = candidates.get(0);
                boolean updateUrl = intent.formUrl() != null;
                boolean updateDeadline = intent.deadlineInstant() != null;
                addFormSpec(form, intent.formUrl(), updateUrl, intent.deadlineInstant(), updateDeadline, zone, specs, versions);
            }

            if (intent.wantsAssignmentUpdate()) {
                List<Assignment> candidates = editableAssignments(roomId, actor, intent.assignmentTitleHint());
                if (candidates.isEmpty()) {
                    return clarify("No editable assignment matching your request was found under your authorship in this classroom.");
                }
                if (candidates.size() > 1) {
                    return clarify("Multiple editable assignments match your request ("
                            + candidates.stream().map(Assignment::getTitle).collect(Collectors.joining(", "))
                            + "). Please specify the assignment title.");
                }
                Assignment asg = candidates.get(0);
                boolean updateUrl = intent.assignmentUrl() != null;
                boolean updateDue = intent.deadlineInstant() != null;
                addAssignmentSpec(asg, intent.assignmentUrl(), updateUrl, intent.deadlineInstant(), updateDue, zone, specs, versions);
            }
        }

        CourseworkBatchPayload payload = new CourseworkBatchPayload(zone.getId(), List.copyOf(specs));
        CourseworkVersionSnapshot snapshot = new CourseworkVersionSnapshot(List.copyOf(versions));
        String payloadJson = toJson(payload);
        String snapshotJson = toJson(snapshot);
        String hash = sha256(CMD_COURSEWORK_BATCH + "|" + roomId + "|" + actor.getUser().getId() + "|" + payloadJson + "|" + snapshotJson);

        AssistantAction action = new AssistantAction(actor.getUser(), prompt, CMD_COURSEWORK_BATCH, payloadJson);
        action.setClassroom(actor.getRoom());
        action.setVersionSnapshotJson(snapshotJson);
        action.setPreviewHash(hash);
        action = actionRepository.saveAndFlush(action);

        return new ClassroomAssistantReply(
                AssistantReply.Type.CONFIRM,
                "Review the coursework changes below and confirm to apply them.",
                List.of(),
                toCourseworkPreview(action, payload));
    }

    private ClassroomActionTransitionResponse confirmCourseworkBatch(
            Long roomId, ClassroomMember actor, AssistantAction action) {
        CourseworkBatchPayload payload = fromJson(action.getPayloadJson(), CourseworkBatchPayload.class);
        CourseworkVersionSnapshot expectedSnap = fromJson(action.getVersionSnapshotJson(), CourseworkVersionSnapshot.class);
        verifyCourseworkSnapshot(roomId, actor, expectedSnap);

        List<Object> outcomes = new ArrayList<>();
        List<CourseworkItemVersion> afterVersions = new ArrayList<>();
        for (CourseworkItemSpec item : payload.items()) {
            if ("FORM".equals(item.kind())) {
                ClassroomFormResponse res = courseworkService.patchFormUrlAndDeadline(
                        roomId, item.id(), item.afterUrl(), item.updateUrl(), item.afterDueAt(), item.updateDueAt());
                outcomes.add(res);
                afterVersions.add(snapshotForm(formRepository.findByIdAndClassroomId(item.id(), roomId).orElseThrow()));
            } else {
                ClassroomAssignmentResponse res = courseworkService.patchAssignmentLinkAndDueAt(
                        roomId, item.id(), item.afterUrl(), item.updateUrl(), item.afterDueAt(), item.updateDueAt());
                outcomes.add(res);
                afterVersions.add(snapshotAssignment(assignmentRepository.findByIdAndClassroomId(item.id(), roomId).orElseThrow()));
            }
        }

        String summary = summarizeCourseworkBatch(payload);
        ClassroomNotificationResponse note = notificationService.publishIfAbsent(
                actor.getRoom(),
                null,
                actor.getUser(),
                "COURSEWORK_UPDATED",
                "Coursework updated",
                summary,
                applyDedupeKey(action));

        StoredExecutionResult execResult = new StoredExecutionResult(
                CMD_COURSEWORK_BATCH,
                null,
                null,
                null,
                toJson(new CourseworkVersionSnapshot(List.copyOf(afterVersions))),
                outcomes);
        action.setResultJson(toJson(execResult));
        action.transitionTo(ActionStatus.APPLIED);
        action.bumpRevision();
        actionRepository.saveAndFlush(action);

        return new ClassroomActionTransitionResponse(
                action.getId(), action.getStatus(), action.getRevision(), false, outcomes, note, "Coursework updates applied.");
    }

    private ClassroomActionTransitionResponse undoCourseworkBatch(
            Long roomId, ClassroomMember actor, AssistantAction action, ActionStatus next) {
        CourseworkBatchPayload payload = fromJson(action.getPayloadJson(), CourseworkBatchPayload.class);
        StoredExecutionResult execResult = fromJson(action.getResultJson(), StoredExecutionResult.class);
        CourseworkVersionSnapshot afterSnap = fromJson(execResult.afterVersionSnapshotJson(), CourseworkVersionSnapshot.class);
        verifyCourseworkSnapshot(roomId, actor, afterSnap);

        List<Object> outcomes = new ArrayList<>();
        List<CourseworkItemVersion> restoredVersions = new ArrayList<>();
        for (CourseworkItemSpec item : payload.items()) {
            if ("FORM".equals(item.kind())) {
                outcomes.add(courseworkService.patchFormUrlAndDeadline(
                        roomId, item.id(), item.beforeUrl(), item.updateUrl(), item.beforeDueAt(), item.updateDueAt()));
                restoredVersions.add(snapshotForm(formRepository.findByIdAndClassroomId(item.id(), roomId).orElseThrow()));
            } else {
                outcomes.add(courseworkService.patchAssignmentLinkAndDueAt(
                        roomId, item.id(), item.beforeUrl(), item.updateUrl(), item.beforeDueAt(), item.updateDueAt()));
                restoredVersions.add(snapshotAssignment(assignmentRepository.findByIdAndClassroomId(item.id(), roomId).orElseThrow()));
            }
        }

        action.setVersionSnapshotJson(toJson(new CourseworkVersionSnapshot(List.copyOf(restoredVersions))));
        action.transitionTo(next);
        action.bumpRevision();
        actionRepository.saveAndFlush(action);

        ClassroomNotificationResponse note = notificationService.publishIfAbsent(
                actor.getRoom(),
                null,
                actor.getUser(),
                "ACTION_REVERSED",
                "Coursework update reversed",
                "Reverted: " + summarizeCourseworkBatch(payload),
                "assistant-action:" + action.getId() + ":undo:" + action.getRevision());

        return new ClassroomActionTransitionResponse(
                action.getId(), action.getStatus(), action.getRevision(), false, outcomes, note, "Coursework update undone.");
    }

    private ClassroomActionTransitionResponse redoCourseworkBatch(
            Long roomId, ClassroomMember actor, AssistantAction action) {
        CourseworkBatchPayload payload = fromJson(action.getPayloadJson(), CourseworkBatchPayload.class);
        CourseworkVersionSnapshot expectedSnap = fromJson(action.getVersionSnapshotJson(), CourseworkVersionSnapshot.class);
        verifyCourseworkSnapshot(roomId, actor, expectedSnap);

        List<Object> outcomes = new ArrayList<>();
        List<CourseworkItemVersion> afterVersions = new ArrayList<>();
        for (CourseworkItemSpec item : payload.items()) {
            if ("FORM".equals(item.kind())) {
                outcomes.add(courseworkService.patchFormUrlAndDeadline(
                        roomId, item.id(), item.afterUrl(), item.updateUrl(), item.afterDueAt(), item.updateDueAt()));
                afterVersions.add(snapshotForm(formRepository.findByIdAndClassroomId(item.id(), roomId).orElseThrow()));
            } else {
                outcomes.add(courseworkService.patchAssignmentLinkAndDueAt(
                        roomId, item.id(), item.afterUrl(), item.updateUrl(), item.afterDueAt(), item.updateDueAt()));
                afterVersions.add(snapshotAssignment(assignmentRepository.findByIdAndClassroomId(item.id(), roomId).orElseThrow()));
            }
        }

        StoredExecutionResult refreshedExec = new StoredExecutionResult(
                CMD_COURSEWORK_BATCH, null, null, null,
                toJson(new CourseworkVersionSnapshot(List.copyOf(afterVersions))), outcomes);
        action.setResultJson(toJson(refreshedExec));
        action.transitionTo(ActionStatus.APPLIED);
        action.bumpRevision();
        actionRepository.saveAndFlush(action);

        ClassroomNotificationResponse note = notificationService.publishIfAbsent(
                actor.getRoom(),
                null,
                actor.getUser(),
                "COURSEWORK_UPDATED",
                "Coursework update reapplied",
                summarizeCourseworkBatch(payload),
                "assistant-action:" + action.getId() + ":redo:" + action.getRevision());

        return new ClassroomActionTransitionResponse(
                action.getId(), action.getStatus(), action.getRevision(), false, outcomes, note, "Coursework updates reapplied.");
    }

    // ---- Routine Cancel / Reschedule Prepare / Confirm / Undo / Redo ----

    private ClassroomAssistantReply prepareRoutineChange(
            Long roomId, ClassroomMember actor, String prompt, ParsedClassroomIntent intent, ZoneId zone) {
        if (actor.getRole() != RoleName.CR) {
            return new ClassroomAssistantReply(
                    AssistantReply.Type.ANSWER,
                    "Only a classroom CR can cancel or reschedule routine classes.",
                    List.of(), null);
        }

        List<RoutineSlot> roomSlots = slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(roomId);
        List<RoutineSlot> matches = roomSlots.stream()
                .filter(slot -> intent.dayOfWeek() == null || slot.getDay() == intent.dayOfWeek())
                .filter(slot -> intent.teacherHint() == null || (slot.getTeacher() != null
                        && slot.getTeacher().getName().toLowerCase(Locale.ROOT)
                                .contains(intent.teacherHint().toLowerCase(Locale.ROOT))))
                .filter(slot -> intent.subjectCode() == null
                        || slot.getSubject().getCode().equalsIgnoreCase(intent.subjectCode()))
                .filter(slot -> intent.sectionHint() == null || (slot.getSection() != null
                        && resolveSectionByToken(List.of(slot.getSection()), intent.sectionHint()).isPresent()))
                .filter(slot -> intent.fromTime() == null || Objects.equals(slot.getStartTime(), intent.fromTime()))
                .toList();

        if (matches.isEmpty()) {
            return new ClassroomAssistantReply(
                    AssistantReply.Type.ANSWER,
                    "No matching class slot was found in this classroom's routine.",
                    List.of(), null);
        }
        if (matches.size() > 1) {
            String candidates = matches.stream()
                    .map(s -> (s.getSection() == null ? "General" : s.getSection().getName())
                            + " · " + s.getSubject().getCode()
                            + (s.getTeacher() == null ? "" : " · " + s.getTeacher().getName())
                            + " · " + s.getDay() + " " + s.getStartTime() + "-" + s.getEndTime()
                            + " (Room " + s.getRoom() + ")")
                    .collect(Collectors.joining("; "));
            return clarify("Multiple routine classes match your request: " + candidates
                    + ". Which section, subject, or current time did you mean?");
        }

        RoutineSlot slot = matches.get(0);
        boolean isCancel = intent.type() == ClassroomIntentType.CANCEL_CLASS;
        boolean recurring = intent.recurring();

        LocalDate targetDate = null;
        if (!recurring) {
            targetDate = intent.explicitDate() != null
                    ? intent.explicitDate()
                    : LocalDate.now(clock.withZone(zone)).with(TemporalAdjusters.nextOrSame(slot.getDay()));
            if (targetDate.getDayOfWeek() != slot.getDay()) {
                return clarify("Date " + targetDate + " is a " + targetDate.getDayOfWeek()
                        + ", which does not match the slot's day " + slot.getDay() + ".");
            }
            if (!isCancel && intent.newDay() != null && intent.newDay() != slot.getDay()) {
                return clarify("Single-occurrence rescheduling updates the time/room on " + targetDate
                        + ". To move a class to " + intent.newDay()
                        + ", ask for a recurring routine change.");
            }
        }

        DayOfWeek afterDay = slot.getDay();
        LocalTime afterStart = slot.getStartTime();
        LocalTime afterEnd = slot.getEndTime();
        String afterRoom = slot.getRoom();
        List<String> warnings = new ArrayList<>();

        if (!isCancel) {
            afterDay = recurring && intent.newDay() != null ? intent.newDay() : slot.getDay();
            afterStart = intent.newStartTime();
            Duration originalDuration = Duration.between(slot.getStartTime(), slot.getEndTime());
            afterEnd = intent.newEndTime() != null ? intent.newEndTime() : afterStart.plus(originalDuration);
            if (!afterEnd.isAfter(afterStart)) {
                return clarify("Rescheduled end time must be after " + afterStart + ".");
            }
            afterRoom = intent.newRoom() != null ? intent.newRoom() : slot.getRoom();

            try {
                if (recurring) {
                    routineService.checkRecurringOverlap(
                            roomId, slot.getSection().getId(), afterDay, afterStart, afterEnd, slot.getId());
                } else {
                    routineService.checkSingleDateOverlap(
                            roomId, slot.getSection().getId(), targetDate, afterStart, afterEnd, slot.getId());
                }
            } catch (ConflictException overlap) {
                return clarify(overlap.getMessage() + " Please choose another time.");
            }

            warnings.addAll(formatTeacherConflicts(routineService.previewTeacherConflicts(
                    roomId, slot.getId(), slot.getSection().getId(), afterDay, afterStart, afterEnd, slot.getTeacher())));
        }

        RoutineException existingEx = recurring
                ? null
                : exceptionRepository.findBySlotIdAndExceptionDate(slot.getId(), targetDate).orElse(null);

        RoutineChangePayload payload = new RoutineChangePayload(
                recurring ? "RECURRING_TIMETABLE" : "SINGLE_OCCURRENCE",
                recurring,
                isCancel ? "CANCEL" : "RESCHEDULE",
                slot.getId(),
                slot.getSection().getId(),
                slot.getSection().getName(),
                slot.getSubject().getCode(),
                slot.getSubject().getTitle(),
                slot.getSubject().getId(),
                slot.getTeacher() == null ? null : slot.getTeacher().getId(),
                slot.getTeacher() == null ? null : slot.getTeacher().getName(),
                targetDate,
                slot.getDay(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getRoom(),
                afterDay,
                afterStart,
                afterEnd,
                afterRoom,
                zone.getId());

        RoutineVersionSnapshot snapshot = new RoutineVersionSnapshot(snapshotSlot(slot), snapshotException(existingEx));
        String payloadJson = toJson(payload);
        String snapshotJson = toJson(snapshot);
        String hash = sha256(CMD_ROUTINE_CHANGE + "|" + roomId + "|" + actor.getUser().getId() + "|" + payloadJson + "|" + snapshotJson);

        AssistantAction action = new AssistantAction(actor.getUser(), prompt, CMD_ROUTINE_CHANGE, payloadJson);
        action.setClassroom(actor.getRoom());
        action.setVersionSnapshotJson(snapshotJson);
        action.setPreviewHash(hash);
        action = actionRepository.saveAndFlush(action);

        return new ClassroomAssistantReply(
                AssistantReply.Type.CONFIRM,
                "Review this routine change and confirm to apply it.",
                List.of(),
                toRoutinePreview(action, payload, warnings));
    }

    private ClassroomActionTransitionResponse confirmRoutineChange(
            Long roomId, ClassroomMember actor, AssistantAction action) {
        RoutineChangePayload payload = fromJson(action.getPayloadJson(), RoutineChangePayload.class);
        RoutineVersionSnapshot expectedSnap = fromJson(action.getVersionSnapshotJson(), RoutineVersionSnapshot.class);
        verifyRoutineSnapshot(roomId, payload, expectedSnap);

        Object outcome;
        Long e10ChangeId = null;
        Long e10Revision = null;
        Long createdExceptionId = null;
        RoutineVersionSnapshot afterSnap;

        if (!payload.recurring()) {
            RoutineExceptionType type = "CANCEL".equals(payload.actionKind())
                    ? RoutineExceptionType.CANCELLED
                    : RoutineExceptionType.RESCHEDULED;
            RoutineExceptionRequest req = new RoutineExceptionRequest(
                    payload.targetDate(),
                    type,
                    type == RoutineExceptionType.RESCHEDULED ? payload.afterStart() : null,
                    type == RoutineExceptionType.RESCHEDULED ? payload.afterEnd() : null,
                    type == RoutineExceptionType.RESCHEDULED ? payload.afterRoom() : null,
                    type == RoutineExceptionType.RESCHEDULED ? payload.teacherId() : null,
                    "Assistant action #" + action.getId());
            RoutineExceptionResponse res = routineService.upsertException(roomId, payload.slotId(), req, false);
            exceptionRepository.flush();
            RoutineException savedEx = exceptionRepository.findByIdAndClassroomId(res.id(), roomId).orElseThrow();
            RoutineSlot liveSlot = slotRepository.findByIdAndClassroomId(payload.slotId(), roomId).orElseThrow();
            createdExceptionId = savedEx.getId();
            afterSnap = new RoutineVersionSnapshot(snapshotSlot(liveSlot), snapshotException(savedEx));
            outcome = res;
        } else {
            if ("CANCEL".equals(payload.actionKind())) {
                routineService.deleteSlot(roomId, payload.slotId());
                outcome = Map.of("deletedSlotId", payload.slotId(), "section", payload.sectionName());
                afterSnap = new RoutineVersionSnapshot(null, null);
            } else {
                SectionRoutineSlotRequest req = new SectionRoutineSlotRequest(
                        payload.sectionId(),
                        payload.afterDay(),
                        payload.afterStart(),
                        payload.afterEnd(),
                        payload.afterRoom(),
                        payload.subjectId(),
                        payload.teacherId());
                outcome = routineService.updateSlot(roomId, payload.slotId(), req, false);
                RoutineSlot updated = slotRepository.findByIdAndClassroomId(payload.slotId(), roomId).orElseThrow();
                afterSnap = new RoutineVersionSnapshot(snapshotSlot(updated), null);
            }
            RoutineChange change = routineService.latestRecordedChangeForSlot(
                    roomId, actor.getUser().getId(), payload.slotId());
            e10ChangeId = change.getId();
            e10Revision = change.revision;
            action.setOperationId(change.operationId);
        }

        ClassSection section = classrooms.requireSection(roomId, payload.sectionId());
        String summary = summarizeRoutineChange(payload);
        String eventType = "CANCEL".equals(payload.actionKind()) ? "ROUTINE_CLASS_CANCELLED" : "ROUTINE_CLASS_RESCHEDULED";
        ClassroomNotificationResponse note = notificationService.publishIfAbsent(
                actor.getRoom(),
                section,
                actor.getUser(),
                eventType,
                "Routine updated (" + payload.sectionName() + ")",
                summary,
                applyDedupeKey(action));

        StoredExecutionResult execResult = new StoredExecutionResult(
                CMD_ROUTINE_CHANGE,
                e10ChangeId,
                e10Revision,
                createdExceptionId,
                toJson(afterSnap),
                outcome);
        action.setResultJson(toJson(execResult));
        action.transitionTo(ActionStatus.APPLIED);
        action.bumpRevision();
        actionRepository.saveAndFlush(action);

        return new ClassroomActionTransitionResponse(
                action.getId(), action.getStatus(), action.getRevision(), false, outcome, note, "Routine change applied.");
    }

    private ClassroomActionTransitionResponse undoRoutineChange(
            Long roomId, ClassroomMember actor, AssistantAction action, ActionStatus next) {
        RoutineChangePayload payload = fromJson(action.getPayloadJson(), RoutineChangePayload.class);
        StoredExecutionResult execResult = fromJson(action.getResultJson(), StoredExecutionResult.class);
        RoutineVersionSnapshot beforeSnap = fromJson(action.getVersionSnapshotJson(), RoutineVersionSnapshot.class);

        Object outcome;
        if (payload.recurring()) {
            routineService.transition(roomId, execResult.e10ChangeId(), execResult.e10Revision(), false, payload.sectionId(), null);
            RoutineChange updatedChange = routineService.findChange(roomId, actor.getUser().getId(), execResult.e10ChangeId());
            StoredExecutionResult nextExec = new StoredExecutionResult(
                    execResult.kind(), execResult.e10ChangeId(), updatedChange.revision,
                    execResult.createdExceptionId(), execResult.afterVersionSnapshotJson(), execResult.outcome());
            action.setResultJson(toJson(nextExec));
            outcome = Map.of("e10ChangeId", updatedChange.getId(), "e10State", updatedChange.state.name());
        } else {
            RoutineVersionSnapshot afterSnap = fromJson(execResult.afterVersionSnapshotJson(), RoutineVersionSnapshot.class);
            verifyRoutineSnapshot(roomId, payload, afterSnap);
            if (!beforeSnap.exception().existed()) {
                routineService.deleteException(roomId, execResult.createdExceptionId());
                RoutineSlot liveSlot = slotRepository.findByIdAndClassroomId(payload.slotId(), roomId).orElseThrow();
                action.setVersionSnapshotJson(toJson(new RoutineVersionSnapshot(snapshotSlot(liveSlot), snapshotException(null))));
            } else {
                RoutineExceptionVersion prev = beforeSnap.exception();
                routineService.upsertException(roomId, payload.slotId(), new RoutineExceptionRequest(
                        payload.targetDate(),
                        prev.type(),
                        prev.overrideStartTime(),
                        prev.overrideEndTime(),
                        prev.overrideRoom(),
                        prev.overrideTeacherId(),
                        prev.note()), false);
                exceptionRepository.flush();
                RoutineSlot liveSlot = slotRepository.findByIdAndClassroomId(payload.slotId(), roomId).orElseThrow();
                RoutineException restored = exceptionRepository.findBySlotIdAndExceptionDate(payload.slotId(), payload.targetDate()).orElse(null);
                action.setVersionSnapshotJson(toJson(new RoutineVersionSnapshot(snapshotSlot(liveSlot), snapshotException(restored))));
            }
            outcome = Map.of("slotId", payload.slotId(), "date", payload.targetDate().toString(), "undone", true);
        }

        action.transitionTo(next);
        action.bumpRevision();
        actionRepository.saveAndFlush(action);

        ClassSection section = classrooms.requireSection(roomId, payload.sectionId());
        ClassroomNotificationResponse note = notificationService.publishIfAbsent(
                actor.getRoom(),
                section,
                actor.getUser(),
                "ACTION_REVERSED",
                "Routine change reversed (" + payload.sectionName() + ")",
                "Reverted: " + summarizeRoutineChange(payload),
                "assistant-action:" + action.getId() + ":undo:" + action.getRevision());

        return new ClassroomActionTransitionResponse(
                action.getId(), action.getStatus(), action.getRevision(), false, outcome, note, "Routine change undone.");
    }

    private ClassroomActionTransitionResponse redoRoutineChange(
            Long roomId, ClassroomMember actor, AssistantAction action) {
        RoutineChangePayload payload = fromJson(action.getPayloadJson(), RoutineChangePayload.class);
        StoredExecutionResult execResult = fromJson(action.getResultJson(), StoredExecutionResult.class);
        RoutineVersionSnapshot expectedSnap = fromJson(action.getVersionSnapshotJson(), RoutineVersionSnapshot.class);

        Object outcome;
        if (payload.recurring()) {
            routineService.transition(roomId, execResult.e10ChangeId(), execResult.e10Revision(), true, payload.sectionId(), null);
            RoutineChange updatedChange = routineService.findChange(roomId, actor.getUser().getId(), execResult.e10ChangeId());
            StoredExecutionResult nextExec = new StoredExecutionResult(
                    execResult.kind(), execResult.e10ChangeId(), updatedChange.revision,
                    execResult.createdExceptionId(), execResult.afterVersionSnapshotJson(), execResult.outcome());
            action.setResultJson(toJson(nextExec));
            outcome = Map.of("e10ChangeId", updatedChange.getId(), "e10State", updatedChange.state.name());
        } else {
            verifyRoutineSnapshot(roomId, payload, expectedSnap);
            if ("RESCHEDULE".equals(payload.actionKind())) {
                routineService.checkSingleDateOverlap(
                        roomId, payload.sectionId(), payload.targetDate(), payload.afterStart(), payload.afterEnd(), payload.slotId());
            }
            RoutineExceptionType type = "CANCEL".equals(payload.actionKind())
                    ? RoutineExceptionType.CANCELLED
                    : RoutineExceptionType.RESCHEDULED;
            RoutineExceptionResponse res = routineService.upsertException(roomId, payload.slotId(), new RoutineExceptionRequest(
                    payload.targetDate(),
                    type,
                    type == RoutineExceptionType.RESCHEDULED ? payload.afterStart() : null,
                    type == RoutineExceptionType.RESCHEDULED ? payload.afterEnd() : null,
                    type == RoutineExceptionType.RESCHEDULED ? payload.afterRoom() : null,
                    type == RoutineExceptionType.RESCHEDULED ? payload.teacherId() : null,
                    "Assistant action #" + action.getId()), false);
            exceptionRepository.flush();
            RoutineException savedEx = exceptionRepository.findByIdAndClassroomId(res.id(), roomId).orElseThrow();
            RoutineSlot liveSlot = slotRepository.findByIdAndClassroomId(payload.slotId(), roomId).orElseThrow();
            RoutineVersionSnapshot afterSnap = new RoutineVersionSnapshot(snapshotSlot(liveSlot), snapshotException(savedEx));
            StoredExecutionResult nextExec = new StoredExecutionResult(
                    execResult.kind(), null, null, savedEx.getId(), toJson(afterSnap), res);
            action.setResultJson(toJson(nextExec));
            outcome = res;
        }

        action.transitionTo(ActionStatus.APPLIED);
        action.bumpRevision();
        actionRepository.saveAndFlush(action);

        ClassSection section = classrooms.requireSection(roomId, payload.sectionId());
        String eventType = "CANCEL".equals(payload.actionKind()) ? "ROUTINE_CLASS_CANCELLED" : "ROUTINE_CLASS_RESCHEDULED";
        ClassroomNotificationResponse note = notificationService.publishIfAbsent(
                actor.getRoom(),
                section,
                actor.getUser(),
                eventType,
                "Routine change reapplied (" + payload.sectionName() + ")",
                summarizeRoutineChange(payload),
                "assistant-action:" + action.getId() + ":redo:" + action.getRevision());

        return new ClassroomActionTransitionResponse(
                action.getId(), action.getStatus(), action.getRevision(), false, outcome, note, "Routine change reapplied.");
    }

    // ---- Ownership, Snapshot Verification, Previews & Helpers ----

    private AssistantAction ownedAction(Long roomId, Long actionId, User user) {
        AssistantAction action = actionRepository.findLockedById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("AssistantAction", actionId));
        if (action.getClassroom() == null || !Objects.equals(action.getClassroom().getId(), roomId)) {
            throw new ResourceNotFoundException("AssistantAction", actionId);
        }
        if (!Objects.equals(action.getCreatedBy().getId(), user.getId())) {
            throw new ForbiddenOperationException("Only the requesting user can confirm or change this preview.");
        }
        return action;
    }

    private static void requireActionPrivilege(ClassroomMember actor, String commandType) {
        if (CMD_ROUTINE_CHANGE.equals(commandType) && actor.getRole() != RoleName.CR) {
            throw new ForbiddenOperationException("Only a classroom CR can execute routine changes.");
        }
        if (CMD_COURSEWORK_BATCH.equals(commandType)
                && actor.getRole() != RoleName.CR
                && actor.getRole() != RoleName.TEACHER) {
            throw new ForbiddenOperationException("Only classroom staff can execute coursework updates.");
        }
    }

    private List<ClassForm> editableForms(Long roomId, ClassroomMember actor, String titleHint) {
        return formRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                .filter(f -> !f.isArchived())
                .filter(f -> canModifyForm(roomId, f, actor))
                .filter(f -> titleHint == null
                        || f.getTitle().toLowerCase(Locale.ROOT).contains(titleHint.toLowerCase(Locale.ROOT)))
                .toList();
    }

    private List<Assignment> editableAssignments(Long roomId, ClassroomMember actor, String titleHint) {
        return assignmentRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                .filter(a -> a.getStatus() != AssignmentStatus.CLOSED && a.getStatus() != AssignmentStatus.ARCHIVED)
                .filter(a -> canModifyAssignment(roomId, a, actor))
                .filter(a -> titleHint == null
                        || a.getTitle().toLowerCase(Locale.ROOT).contains(titleHint.toLowerCase(Locale.ROOT)))
                .toList();
    }

    private boolean canModifyForm(Long roomId, ClassForm form, ClassroomMember actor) {
        if (Objects.equals(form.getAuthor().getId(), actor.getUser().getId())) {
            return true;
        }
        return !authorshipGuard.isTeacherAuthor(roomId, form.getAuthor()) && actor.getRole() == RoleName.CR;
    }

    private boolean canModifyAssignment(Long roomId, Assignment asg, ClassroomMember actor) {
        if (Objects.equals(asg.getAuthor().getId(), actor.getUser().getId())) {
            return true;
        }
        return !authorshipGuard.isTeacherAuthor(roomId, asg.getAuthor()) && actor.getRole() == RoleName.CR;
    }

    private void verifyCourseworkSnapshot(Long roomId, ClassroomMember actor, CourseworkVersionSnapshot snapshot) {
        for (CourseworkItemVersion expected : snapshot.items()) {
            if ("FORM".equals(expected.kind())) {
                ClassForm live = formRepository.findByIdAndClassroomId(expected.id(), roomId)
                        .orElseThrow(() -> new ConflictException("Form '" + expected.title() + "' was deleted; please re-preview."));
                authorshipGuard.requireCanModify(roomId, live.getAuthor(), actor, "form");
                CourseworkItemVersion current = snapshotForm(live);
                if (!versionsMatch(expected, current)) {
                    throw new ConflictException("Form '" + live.getTitle()
                            + "' changed after preview; please re-preview before confirming.");
                }
            } else {
                Assignment live = assignmentRepository.findByIdAndClassroomId(expected.id(), roomId)
                        .orElseThrow(() -> new ConflictException("Assignment '" + expected.title() + "' was deleted; please re-preview."));
                authorshipGuard.requireCanModify(roomId, live.getAuthor(), actor, "assignment");
                CourseworkItemVersion current = snapshotAssignment(live);
                if (!versionsMatch(expected, current)) {
                    throw new ConflictException("Assignment '" + live.getTitle()
                            + "' changed after preview; please re-preview before confirming.");
                }
            }
        }
    }

    private void verifyRoutineSnapshot(Long roomId, RoutineChangePayload payload, RoutineVersionSnapshot expected) {
        RoutineSlot liveSlot = slotRepository.findByIdAndClassroomId(payload.slotId(), roomId)
                .orElseThrow(() -> new ConflictException("Routine slot was deleted after preview; please re-preview."));
        RoutineSlotVersion currentSlot = snapshotSlot(liveSlot);
        if (!slotVersionsMatch(expected.slot(), currentSlot)) {
            throw new ConflictException("Routine slot was edited after preview; please re-preview before confirming.");
        }
        if (!payload.recurring()) {
            RoutineException liveEx = exceptionRepository
                    .findBySlotIdAndExceptionDate(payload.slotId(), payload.targetDate())
                    .orElse(null);
            RoutineExceptionVersion currentEx = snapshotException(liveEx);
            if (!exceptionVersionsMatch(expected.exception(), currentEx)) {
                throw new ConflictException("Date exception was modified after preview; please re-preview before confirming.");
            }
        }
    }

    private static boolean versionsMatch(CourseworkItemVersion a, CourseworkItemVersion b) {
        return Objects.equals(trunc(a.updatedAt()), trunc(b.updatedAt()))
                && Objects.equals(a.title(), b.title())
                && Objects.equals(a.url(), b.url())
                && Objects.equals(trunc(a.dueAt()), trunc(b.dueAt()))
                && Objects.equals(a.statusOrArchived(), b.statusOrArchived());
    }

    private static boolean slotVersionsMatch(RoutineSlotVersion a, RoutineSlotVersion b) {
        if (a == null || b == null) {
            return Objects.equals(a, b);
        }
        return Objects.equals(trunc(a.updatedAt()), trunc(b.updatedAt()))
                && Objects.equals(a.sectionId(), b.sectionId())
                && a.day() == b.day()
                && Objects.equals(a.startTime(), b.startTime())
                && Objects.equals(a.endTime(), b.endTime())
                && Objects.equals(a.room(), b.room())
                && Objects.equals(a.subjectId(), b.subjectId())
                && Objects.equals(a.teacherId(), b.teacherId());
    }

    private static boolean exceptionVersionsMatch(RoutineExceptionVersion a, RoutineExceptionVersion b) {
        if (a == null || b == null) {
            return Objects.equals(a, b);
        }
        return a.existed() == b.existed()
                && Objects.equals(a.exceptionId(), b.exceptionId())
                && Objects.equals(trunc(a.updatedAt()), trunc(b.updatedAt()))
                && a.type() == b.type()
                && Objects.equals(a.overrideStartTime(), b.overrideStartTime())
                && Objects.equals(a.overrideEndTime(), b.overrideEndTime())
                && Objects.equals(a.overrideRoom(), b.overrideRoom())
                && Objects.equals(a.overrideTeacherId(), b.overrideTeacherId())
                && Objects.equals(a.note(), b.note());
    }

    private static Instant trunc(Instant value) {
        return value == null ? null : value.truncatedTo(ChronoUnit.MILLIS);
    }

    private static CourseworkItemVersion snapshotForm(ClassForm form) {
        return new CourseworkItemVersion(
                "FORM",
                form.getId(),
                form.getUpdatedAt(),
                form.getTitle(),
                form.getUrl(),
                form.getDeadline(),
                Boolean.toString(form.isArchived()));
    }

    private static CourseworkItemVersion snapshotAssignment(Assignment asg) {
        return new CourseworkItemVersion(
                "ASSIGNMENT",
                asg.getId(),
                asg.getUpdatedAt(),
                asg.getTitle(),
                asg.getLink(),
                asg.getDueAt(),
                asg.getStatus().name());
    }

    private static RoutineSlotVersion snapshotSlot(RoutineSlot slot) {
        if (slot == null) {
            return null;
        }
        return new RoutineSlotVersion(
                slot.getId(),
                slot.getUpdatedAt(),
                slot.getSection() == null ? null : slot.getSection().getId(),
                slot.getDay(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getRoom(),
                slot.getSubject().getId(),
                slot.getTeacher() == null ? null : slot.getTeacher().getId());
    }

    private static RoutineExceptionVersion snapshotException(RoutineException ex) {
        if (ex == null) {
            return new RoutineExceptionVersion(false, null, null, null, null, null, null, null, null);
        }
        return new RoutineExceptionVersion(
                true,
                ex.getId(),
                ex.getUpdatedAt(),
                ex.getType(),
                ex.getOverrideStartTime(),
                ex.getOverrideEndTime(),
                ex.getOverrideRoom(),
                ex.getOverrideTeacher() == null ? null : ex.getOverrideTeacher().getId(),
                ex.getNote());
    }

    private void addFormSpec(
            ClassForm form, String newUrl, boolean updateUrl, Instant newDeadline, boolean updateDeadline,
            ZoneId zone, List<CourseworkItemSpec> specs, List<CourseworkItemVersion> versions) {
        String effectiveUrl = updateUrl ? newUrl : form.getUrl();
        Instant effectiveDeadline = updateDeadline ? newDeadline : form.getDeadline();
        specs.add(new CourseworkItemSpec(
                "FORM", form.getId(), form.getTitle(),
                form.getUrl(), effectiveUrl, updateUrl,
                form.getDeadline(), effectiveDeadline, updateDeadline,
                formatInstant(form.getDeadline(), zone), formatInstant(effectiveDeadline, zone)));
        versions.add(snapshotForm(form));
    }

    private void addAssignmentSpec(
            Assignment asg, String newLink, boolean updateLink, Instant newDueAt, boolean updateDueAt,
            ZoneId zone, List<CourseworkItemSpec> specs, List<CourseworkItemVersion> versions) {
        String effectiveLink = updateLink ? newLink : asg.getLink();
        Instant effectiveDue = updateDueAt ? newDueAt : asg.getDueAt();
        specs.add(new CourseworkItemSpec(
                "ASSIGNMENT", asg.getId(), asg.getTitle(),
                asg.getLink(), effectiveLink, updateLink,
                asg.getDueAt(), effectiveDue, updateDueAt,
                formatInstant(asg.getDueAt(), zone), formatInstant(effectiveDue, zone)));
        versions.add(snapshotAssignment(asg));
    }

    private ClassroomActionPreview toCourseworkPreview(AssistantAction action, CourseworkBatchPayload payload) {
        List<Map<String, Object>> beforeList = new ArrayList<>();
        List<Map<String, Object>> afterList = new ArrayList<>();
        for (CourseworkItemSpec item : payload.items()) {
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("kind", item.kind());
            b.put("id", item.id());
            b.put("title", item.title());
            b.put("url", item.beforeUrl());
            b.put("deadline", item.beforeDueFormatted());
            beforeList.add(b);

            Map<String, Object> a = new LinkedHashMap<>();
            a.put("kind", item.kind());
            a.put("id", item.id());
            a.put("title", item.title());
            a.put("url", item.afterUrl());
            a.put("deadline", item.afterDueFormatted());
            afterList.add(a);
        }
        return new ClassroomActionPreview(
                action.getId(),
                CMD_COURSEWORK_BATCH,
                "COURSEWORK_BATCH (" + payload.items().size() + " item" + (payload.items().size() == 1 ? "" : "s") + ")",
                summarizeCourseworkBatch(payload),
                action.getPreviewHash(),
                payload.timeZone(),
                beforeList,
                afterList,
                List.of(),
                "All approved classroom members",
                action.getStatus(),
                action.getRevision());
    }

    private ClassroomActionPreview toRoutinePreview(
            AssistantAction action, RoutineChangePayload payload, List<String> warnings) {
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("section", payload.sectionName());
        before.put("subject", payload.subjectCode() + " " + payload.subjectTitle());
        before.put("teacher", payload.teacherName());
        before.put("day", payload.beforeDay().name());
        if (payload.targetDate() != null) {
            before.put("date", payload.targetDate().toString());
        }
        before.put("time", payload.beforeStart() + "-" + payload.beforeEnd());
        before.put("room", payload.beforeRoom());
        before.put("status", "SCHEDULED");

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("section", payload.sectionName());
        after.put("subject", payload.subjectCode() + " " + payload.subjectTitle());
        after.put("teacher", payload.teacherName());
        if ("CANCEL".equals(payload.actionKind())) {
            after.put("status", payload.recurring() ? "REMOVED_FROM_TIMETABLE" : "CANCELLED_ON_DATE");
            if (payload.targetDate() != null) {
                after.put("date", payload.targetDate().toString());
            }
        } else {
            after.put("status", payload.recurring() ? "RECURRING_UPDATED" : "RESCHEDULED_ON_DATE");
            after.put("day", payload.afterDay().name());
            if (payload.targetDate() != null) {
                after.put("date", payload.targetDate().toString());
            }
            after.put("time", payload.afterStart() + "-" + payload.afterEnd());
            after.put("room", payload.afterRoom());
        }

        String scopeLabel = payload.recurring()
                ? "RECURRING_TIMETABLE (every " + payload.beforeDay() + ")"
                : "ONE_OCCURRENCE (" + payload.targetDate() + ") — recurring timetable preserved";

        return new ClassroomActionPreview(
                action.getId(),
                CMD_ROUTINE_CHANGE,
                scopeLabel,
                summarizeRoutineChange(payload),
                action.getPreviewHash(),
                payload.timeZone(),
                before,
                after,
                List.copyOf(warnings),
                "Section " + payload.sectionName() + " students and classroom staff",
                action.getStatus(),
                action.getRevision());
    }

    private static String summarizeCourseworkBatch(CourseworkBatchPayload payload) {
        return payload.items().stream()
                .map(i -> i.kind().toLowerCase(Locale.ROOT) + " '" + i.title() + "'")
                .collect(Collectors.joining(" and ", "Update ", " (" + payload.timeZone() + ")"));
    }

    private static String summarizeRoutineChange(RoutineChangePayload payload) {
        String verb = "CANCEL".equals(payload.actionKind()) ? "Cancel " : "Reschedule ";
        String target = payload.subjectCode() + " (" + payload.sectionName()
                + (payload.teacherName() == null ? "" : ", " + payload.teacherName()) + ")";
        if (payload.recurring()) {
            return verb + "recurring " + payload.beforeDay() + " " + target
                    + ("RESCHEDULE".equals(payload.actionKind())
                    ? " to " + payload.afterDay() + " " + payload.afterStart() + "-" + payload.afterEnd()
                    : "");
        }
        return verb + target + " on " + payload.targetDate()
                + ("RESCHEDULE".equals(payload.actionKind())
                ? " to " + payload.afterStart() + "-" + payload.afterEnd()
                : "");
    }

    private static String describeCourseworkCandidates(List<ClassForm> forms, List<Assignment> assignments) {
        List<String> labels = new ArrayList<>();
        forms.forEach(f -> labels.add("Form: " + f.getTitle()));
        assignments.forEach(a -> labels.add("Assignment: " + a.getTitle()));
        return String.join(", ", labels);
    }

    private static List<String> formatTeacherConflicts(List<TeacherConflict> conflicts) {
        return conflicts.stream()
                .map(c -> "Teacher conflict: " + c.teacherName() + " also teaches " + c.subjectCode()
                        + " in Section " + c.conflictingSectionName() + " on " + c.day()
                        + " " + c.start() + "-" + c.end())
                .toList();
    }

    private static ClassroomAssistantReply clarify(String question) {
        return new ClassroomAssistantReply(AssistantReply.Type.CLARIFY, question, List.of(), null);
    }

    private static ZoneId parseTimeZone(String timeZone) {
        if (timeZone == null || timeZone.isBlank()) {
            return ZoneId.of(DEFAULT_ZONE);
        }
        try {
            return ZoneId.of(timeZone.trim());
        } catch (DateTimeException ex) {
            throw new BadRequestException("Invalid timeZone: " + timeZone);
        }
    }

    private static String formatInstant(Instant instant, ZoneId zone) {
        if (instant == null) {
            return null;
        }
        return ZonedDateTime.ofInstant(instant, zone).format(PREVIEW_DT);
    }

    private static String applyDedupeKey(AssistantAction action) {
        return "assistant-action:" + action.getId() + ":apply";
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize classroom assistant state", ex);
        }
    }

    private <T> T fromJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to parse classroom assistant state", ex);
        }
    }

    private static String sha256(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
