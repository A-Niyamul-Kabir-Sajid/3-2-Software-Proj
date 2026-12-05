package edu.kuet.classsync.chat.controller;

import edu.kuet.classsync.chat.dto.ChatMessageResponse;
import edu.kuet.classsync.chat.dto.OnlineUsersResponse;
import edu.kuet.classsync.chat.mediator.ChatMediator;
import edu.kuet.classsync.chat.service.ChatService;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chat")
public class ChatController {

    private final ChatService chatService;
    private final ChatMediator mediator;

    public ChatController(ChatService chatService, ChatMediator mediator) {
        this.chatService = chatService;
        this.mediator = mediator;
    }

    @GetMapping("/messages")
    public List<ChatMessageResponse> history(
            @RequestParam(required = false) Instant before,
            @RequestParam(defaultValue = "30") int size) {
        return chatService.history(before, size);
    }

    @DeleteMapping("/messages/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        chatService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/online")
    public OnlineUsersResponse online() {
        return mediator.onlineUsers();
    }
}
