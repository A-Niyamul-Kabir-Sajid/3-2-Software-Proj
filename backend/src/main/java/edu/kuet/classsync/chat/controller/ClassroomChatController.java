package edu.kuet.classsync.chat.controller;

import edu.kuet.classsync.chat.dto.ChatMessageResponse;
import edu.kuet.classsync.chat.dto.ChatSendRequest;
import edu.kuet.classsync.chat.dto.OnlineUsersResponse;
import edu.kuet.classsync.chat.mediator.ChatMediator;
import edu.kuet.classsync.chat.service.ChatService;
import edu.kuet.classsync.classroom.ClassroomService;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Classroom-scoped group chat REST API (shared across all sections of the classroom). */
@RestController
@RequestMapping("/api/v1/classrooms/{roomId}/chat")
public class ClassroomChatController {

    private final ChatService chatService;
    private final ChatMediator mediator;
    private final ClassroomService classrooms;

    public ClassroomChatController(ChatService chatService, ChatMediator mediator, ClassroomService classrooms) {
        this.chatService = chatService;
        this.mediator = mediator;
        this.classrooms = classrooms;
    }

    @GetMapping("/messages")
    public List<ChatMessageResponse> history(
            @PathVariable Long roomId,
            @RequestParam(required = false) Instant before,
            @RequestParam(required = false) Long afterId,
            @RequestParam(defaultValue = "30") int size) {
        return chatService.roomHistory(roomId, before, afterId, size);
    }

    @PostMapping("/messages")
    public ResponseEntity<ChatMessageResponse> send(
            @PathVariable Long roomId,
            @Valid @RequestBody ChatSendRequest request) {
        ChatMessageResponse created = chatService.sendRoomMessage(roomId, request.content(), request.clientMessageId());
        return ResponseEntity.created(URI.create("/api/v1/classrooms/" + roomId + "/chat/messages/" + created.id()))
                .body(created);
    }

    @DeleteMapping("/messages/{messageId}")
    public ResponseEntity<Void> delete(@PathVariable Long roomId, @PathVariable Long messageId) {
        chatService.deleteRoomMessage(roomId, messageId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/online")
    public OnlineUsersResponse online(@PathVariable Long roomId) {
        classrooms.requireMember(roomId);
        return mediator.onlineUsersInRoom(roomId);
    }
}
