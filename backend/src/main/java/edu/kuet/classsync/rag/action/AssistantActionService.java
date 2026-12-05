package edu.kuet.classsync.rag.action;

import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.rag.command.AssistantCommand;
import edu.kuet.classsync.rag.command.CommandFactory;
import edu.kuet.classsync.rag.command.CommandResolution;
import edu.kuet.classsync.rag.dto.AssistantReply;
import edu.kuet.classsync.rag.intent.IntentType;
import edu.kuet.classsync.rag.intent.ParsedIntent;
import edu.kuet.classsync.rag.action.state.AssistantActionStateFactory;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssistantActionService {

    private static final String ROLE_REFUSAL = "Only CR or teachers can make changes.";

    private final AssistantActionRepository actionRepository;
    private final CommandFactory commandFactory;

    public AssistantActionService(AssistantActionRepository actionRepository, CommandFactory commandFactory) {
        this.actionRepository = actionRepository;
        this.commandFactory = commandFactory;
    }

    @Transactional
    public AssistantReply prepare(User user, String prompt, ParsedIntent intent) {
        if (!canManage(user)) {
            return new AssistantReply(AssistantReply.Type.ANSWER, ROLE_REFUSAL, List.of(), null);
        }
        if (intent.type() == IntentType.CLARIFY) {
            return new AssistantReply(AssistantReply.Type.CLARIFY, intent.clarification(), List.of(), null);
        }

        CommandResolution resolution = commandFactory.from(intent, user);
        if (resolution.command() == null) {
            return new AssistantReply(AssistantReply.Type.CLARIFY, resolution.clarification(), List.of(), null);
        }
        AssistantCommand command = resolution.command();
        AssistantAction action = actionRepository.saveAndFlush(new AssistantAction(
                user,
                prompt,
                command.type(),
                commandFactory.toJson(command.payload())));
        AssistantActionPreview preview = new AssistantActionPreview(
                action.getId(), command.summary(), command.before(), command.after());
        return new AssistantReply(
                AssistantReply.Type.CONFIRM,
                "Review this change and confirm to apply it.",
                List.of(),
                preview);
    }

    @Transactional
    public ActionTransitionResponse confirm(Long id, User user) {
        requireManager(user);
        AssistantAction action = ownedAction(id, user);
        ActionStatus next = AssistantActionStateFactory.from(action.getStatus()).confirm();
        AssistantCommand command = commandFactory.from(action);
        Object result = command.execute();
        action.setResultJson(commandFactory.toJson(result));
        action.transitionTo(next);
        actionRepository.save(action);
        return ActionTransitionResponse.applied(result);
    }

    @Transactional
    public ActionTransitionResponse cancel(Long id, User user) {
        AssistantAction action = ownedAction(id, user);
        ActionStatus next = AssistantActionStateFactory.from(action.getStatus()).cancel();
        action.transitionTo(next);
        actionRepository.save(action);
        return ActionTransitionResponse.of(next);
    }

    @Transactional
    public ActionTransitionResponse undo(Long id, User user) {
        requireManager(user);
        AssistantAction action = ownedAction(id, user);
        ActionStatus next = AssistantActionStateFactory.from(action.getStatus()).undo();
        commandFactory.from(action).undo();
        action.transitionTo(next);
        actionRepository.save(action);
        return ActionTransitionResponse.of(next);
    }

    @Transactional(readOnly = true)
    public List<AssistantActionSummary> list(User user, ActionStatus status) {
        requireManager(user);
        return actionRepository.findAllByCreatedByAndStatusOrderByCreatedAtDesc(user, status).stream()
                .map(action -> new AssistantActionSummary(
                        action.getId(),
                        action.getPrompt(),
                        action.getCommandType(),
                        action.getStatus(),
                        action.getCreatedAt()))
                .toList();
    }

    private AssistantAction ownedAction(Long id, User user) {
        AssistantAction action = actionRepository.findLockedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("AssistantAction", id));
        if (!Objects.equals(action.getCreatedBy().getId(), user.getId())) {
            throw new ForbiddenOperationException("Only the action creator can change this assistant action");
        }
        return action;
    }

    private static void requireManager(User user) {
        if (!canManage(user)) {
            throw new ForbiddenOperationException(ROLE_REFUSAL);
        }
    }

    private static boolean canManage(User user) {
        return user != null && (user.hasRole(RoleName.CR) || user.hasRole(RoleName.TEACHER));
    }
}
