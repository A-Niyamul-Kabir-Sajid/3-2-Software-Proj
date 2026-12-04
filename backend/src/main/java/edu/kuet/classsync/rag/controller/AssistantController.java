package edu.kuet.classsync.rag.controller;

import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.rag.action.ActionStatus;
import edu.kuet.classsync.rag.action.ActionTransitionResponse;
import edu.kuet.classsync.rag.action.AssistantActionService;
import edu.kuet.classsync.rag.action.AssistantActionSummary;
import edu.kuet.classsync.rag.dto.AssistantAskRequest;
import edu.kuet.classsync.rag.dto.AssistantReply;
import edu.kuet.classsync.rag.service.RagFacade;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {

    private final RagFacade ragFacade;
    private final CurrentUserProvider currentUser;
    private final AssistantActionService actionService;

    public AssistantController(
            RagFacade ragFacade,
            CurrentUserProvider currentUser,
            AssistantActionService actionService) {
        this.ragFacade = ragFacade;
        this.currentUser = currentUser;
        this.actionService = actionService;
    }

    @PostMapping("/ask")
    public AssistantReply ask(@Valid @RequestBody AssistantAskRequest request) {
        return ragFacade.ask(currentUser.get(), request.prompt());
    }

    @PostMapping("/actions/{id}/confirm")
    @PreAuthorize("hasAnyRole('CR', 'TEACHER')")
    public ActionTransitionResponse confirm(@PathVariable Long id) {
        return actionService.confirm(id, currentUser.get());
    }

    @PostMapping("/actions/{id}/cancel")
    public ActionTransitionResponse cancel(@PathVariable Long id) {
        return actionService.cancel(id, currentUser.get());
    }

    @PostMapping("/actions/{id}/undo")
    @PreAuthorize("hasAnyRole('CR', 'TEACHER')")
    public ActionTransitionResponse undo(@PathVariable Long id) {
        return actionService.undo(id, currentUser.get());
    }

    @GetMapping("/actions")
    @PreAuthorize("hasAnyRole('CR', 'TEACHER')")
    public List<AssistantActionSummary> list(@RequestParam(defaultValue = "PENDING") ActionStatus status) {
        return actionService.list(currentUser.get(), status);
    }
}
