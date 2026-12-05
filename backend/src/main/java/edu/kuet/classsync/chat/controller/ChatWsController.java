package edu.kuet.classsync.chat.controller;

import edu.kuet.classsync.chat.dto.ChatSendRequest;
import edu.kuet.classsync.chat.mediator.ChatMediator;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.messaging.handler.annotation.DestinationVariable;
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

    @MessageMapping("/classrooms/{roomId}/chat.send")
    public void sendToRoom(
            @DestinationVariable Long roomId,
            @Valid ChatSendRequest request,
            Principal principal) {
        User sender = requireSender(principal);
        mediator.sendToClassroom(roomId, sender, request.content(), request.clientMessageId());
    }

    @MessageMapping("/chat.send")
    public void send(@Valid ChatSendRequest request, Principal principal) {
        User sender = requireSender(principal);
        mediator.send(sender, request.content());
    }

    private User requireSender(Principal principal) {
        if (principal == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        return userRepository.findByEmail(principal.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User", principal.getName()));
    }
}
