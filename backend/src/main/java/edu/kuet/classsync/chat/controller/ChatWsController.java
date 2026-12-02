package edu.kuet.classsync.chat.controller;

import edu.kuet.classsync.chat.dto.ChatSendRequest;
import edu.kuet.classsync.chat.mediator.ChatMediator;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

@Controller
public class ChatWsController {

    private final ChatMediator mediator;
    private final UserRepository userRepository;

    public ChatWsController(ChatMediator mediator, UserRepository userRepository) {
        this.mediator = mediator;
        this.userRepository = userRepository;
    }

    @MessageMapping("/chat.send")
    public void send(@Valid ChatSendRequest request, Principal principal) {
        if (principal == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        User sender = userRepository.findByEmail(principal.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User", principal.getName()));
        mediator.send(sender, request.content());
    }
}
