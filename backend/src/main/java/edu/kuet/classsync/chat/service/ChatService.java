package edu.kuet.classsync.chat.service;

import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.chat.dto.ChatMessageResponse;
import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.mapper.ChatMapper;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatService {

    private final ChatMessageRepository repository;
    private final CurrentUserProvider currentUser;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatService(ChatMessageRepository repository, CurrentUserProvider currentUser,
                       SimpMessagingTemplate messagingTemplate) {
        this.repository = repository;
        this.currentUser = currentUser;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> history(Instant before, int size) {
        int boundedSize = Math.max(1, Math.min(size, 100));
        return repository.findNewestBefore(before, PageRequest.of(0, boundedSize))
                .stream()
                .map(ChatMapper::toResponse)
                .toList();
    }

    @Transactional
    public void delete(Long id) {
        ChatMessage message = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Chat message", id));
        User actor = currentUser.get();
        boolean sender = Objects.equals(message.getSender().getId(), actor.getId());
        if (!sender && !actor.hasRole(RoleName.ADMIN)) {
            throw new ForbiddenOperationException("Only the sender or an ADMIN can delete this chat message");
        }
        message.setDeleted(true);
        messagingTemplate.convertAndSend("/topic/class", java.util.Map.of("type", "DELETED", "id", id));
    }
}
