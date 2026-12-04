package edu.kuet.classsync.rag.controller;

import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.rag.dto.AssistantAskRequest;
import edu.kuet.classsync.rag.dto.AssistantReply;
import edu.kuet.classsync.rag.service.RagFacade;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {

    private final RagFacade ragFacade;
    private final CurrentUserProvider currentUser;

    public AssistantController(RagFacade ragFacade, CurrentUserProvider currentUser) {
        this.ragFacade = ragFacade;
        this.currentUser = currentUser;
    }

    @PostMapping("/ask")
    public AssistantReply ask(@Valid @RequestBody AssistantAskRequest request) {
        return ragFacade.ask(currentUser.get(), request.prompt());
    }
}
