package edu.kuet.classsync.rag.command;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.notice.dto.NoticeRequest;
import edu.kuet.classsync.notice.service.NoticeService;
import edu.kuet.classsync.rag.action.AssistantAction;
import edu.kuet.classsync.rag.intent.IntentType;
import edu.kuet.classsync.rag.intent.ParsedIntent;
import edu.kuet.classsync.routine.dto.RoutineSlotRequest;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.routine.service.RoutineService;
import edu.kuet.classsync.user.entity.User;
import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class CommandFactory {

    private final RoutineSlotRepository routineSlotRepository;
    private final RoutineService routineService;
    private final NoticeService noticeService;
    private final ObjectMapper objectMapper;

    public CommandFactory(
            RoutineSlotRepository routineSlotRepository,
            RoutineService routineService,
            NoticeService noticeService,
            ObjectMapper objectMapper) {
        this.routineSlotRepository = routineSlotRepository;
        this.routineService = routineService;
        this.noticeService = noticeService;
        this.objectMapper = objectMapper;
    }

    public CommandResolution from(ParsedIntent intent, User user) {
        if (intent.type() == IntentType.UPDATE_ROUTINE) {
            return routineCommand(intent);
        }
        if (intent.type() == IntentType.CREATE_NOTICE) {
            if (intent.title().length() > 150 || intent.body().length() > 5000) {
                return CommandResolution.clarify("Please keep the notice title under 150 characters and body under 5000.");
            }
            NoticeRequest request = new NoticeRequest(intent.title(), intent.body(), false);
            return CommandResolution.command(new CreateNoticeCommand(noticeService, request, null));
        }
        if (intent.type() == IntentType.CLARIFY) {
            return CommandResolution.clarify(intent.clarification());
        }
        return CommandResolution.clarify("I couldn't identify a supported change to make.");
    }

    public AssistantCommand from(AssistantAction action) {
        try {
            if (UpdateRoutineSlotCommand.TYPE.equals(action.getCommandType())) {
                RoutineUpdatePayload payload = objectMapper.readValue(
                        action.getPayloadJson(), RoutineUpdatePayload.class);
                return new UpdateRoutineSlotCommand(
                        routineService,
                        payload.slotId(),
                        payload.subjectCode(),
                        payload.before(),
                        payload.after(),
                        payload.summary());
            }
            if (CreateNoticeCommand.TYPE.equals(action.getCommandType())) {
                NoticeCommandPayload payload = objectMapper.readValue(
                        action.getPayloadJson(), NoticeCommandPayload.class);
                Long noticeId = null;
                if (action.getResultJson() != null) {
                    JsonNode result = objectMapper.readTree(action.getResultJson());
                    if (result.hasNonNull("id")) {
                        noticeId = result.get("id").asLong();
                    }
                }
                return new CreateNoticeCommand(
                        noticeService,
                        new NoticeRequest(payload.title(), payload.body(), payload.pinned()),
                        noticeId);
            }
            throw new IllegalStateException("Unsupported assistant command type: " + action.getCommandType());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not restore assistant command " + action.getId(), ex);
        }
    }

    public String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize assistant command data", ex);
        }
    }

    private CommandResolution routineCommand(ParsedIntent intent) {
        List<RoutineSlot> candidates = routineSlotRepository.findAllByOrderByDayAscStartTimeAsc().stream()
                .filter(slot -> slot.getDay() == intent.day())
                .filter(slot -> normalizedCode(slot.getSubject().getCode()).equals(normalizedCode(intent.subjectCode())))
                .filter(slot -> intent.fromTime() == null || slot.getStartTime().equals(intent.fromTime()))
                .toList();
        if (candidates.isEmpty()) {
            List<String> options = routineSlotRepository.findAllByOrderByDayAscStartTimeAsc().stream()
                    .filter(slot -> slot.getDay() == intent.day())
                    .filter(slot -> normalizedCode(slot.getSubject().getCode()).equals(normalizedCode(intent.subjectCode())))
                    .map(slot -> slot.getStartTime().toString())
                    .distinct()
                    .toList();
            if (!options.isEmpty() && intent.fromTime() != null) {
                return CommandResolution.clarify("I couldn't find that start time. Available options are "
                        + String.join(", ", options) + ".");
            }
            return CommandResolution.clarify("I couldn't find " + intent.subjectCode() + " on "
                    + intent.day() + ". Please check the subject code and day.");
        }
        if (candidates.size() > 1) {
            String options = candidates.stream()
                    .map(slot -> slot.getStartTime().toString())
                    .distinct()
                    .reduce((left, right) -> left + ", " + right)
                    .orElse("");
            return CommandResolution.clarify("Which " + intent.subjectCode() + " slot on "
                    + intent.day() + " do you mean? Available start times: " + options + ".");
        }

        RoutineSlot slot = candidates.get(0);
        LocalTime targetEnd = intent.toTime().plus(Duration.between(slot.getStartTime(), slot.getEndTime()));
        if (!targetEnd.isAfter(intent.toTime())) {
            return CommandResolution.clarify("That change would move the slot past midnight. Please choose an earlier time.");
        }
        RoutineSlotRequest before = new RoutineSlotRequest(
                slot.getDay(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getRoom(),
                slot.getSubject().getId(),
                slot.getTeacher() == null ? null : slot.getTeacher().getId());
        RoutineSlotRequest after = new RoutineSlotRequest(
                slot.getDay(),
                intent.toTime(),
                targetEnd,
                slot.getRoom(),
                slot.getSubject().getId(),
                slot.getTeacher() == null ? null : slot.getTeacher().getId());
        String summary = "Move " + slot.getSubject().getCode() + " on " + slot.getDay()
                + " " + slot.getStartTime() + " -> " + intent.toTime();
        return CommandResolution.command(new UpdateRoutineSlotCommand(
                routineService, slot.getId(), slot.getSubject().getCode(), before, after, summary));
    }

    private static String normalizedCode(String value) {
        return value == null ? "" : value.replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT);
    }
}
