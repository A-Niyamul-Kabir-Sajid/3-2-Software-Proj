package edu.kuet.classsync.chat.service;

import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.chat.dto.ChatMessageResponse;
import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.mapper.ChatMapper;
import edu.kuet.classsync.chat.mediator.ChatMediator;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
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

/** Service handling classroom-scoped chat history, reconnect catch-up, sending, and deletion. */
@Service
public class ChatService {

    private final ChatMessageRepository repository;
    private final CurrentUserProvider currentUser;
    private final ClassroomService classrooms;
    private final ChatMediator mediator;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatService(
            ChatMessageRepository repository,
            CurrentUserProvider currentUser,
            ClassroomService classrooms,
            ChatMediator mediator,
            SimpMessagingTemplate messagingTemplate) {
        this.repository = repository;
        this.currentUser = currentUser;
        this.classrooms = classrooms;
        this.mediator = mediator;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> roomHistory(Long roomId, Instant before, Long afterId, int size) {
        classrooms.requireMember(roomId);
        int boundedSize = Math.max(1, Math.min(size, 100));
        if (afterId != null) {
            return repository.findRoomAfterId(roomId, afterId, PageRequest.of(0, boundedSize)).stream()
                    .map(ChatMapper::toResponse)
                    .toList();
        }
        return repository.findRoomNewestBefore(roomId, before, PageRequest.of(0, boundedSize)).stream()
                .map(ChatMapper::toResponse)
                .toList();
    }

    @Transactional
    public ChatMessageResponse sendRoomMessage(Long roomId, String content, String clientMessageId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        return mediator.sendToClassroom(roomId, actor.getUser(), content, clientMessageId);
    }

    @Transactional
    public void deleteRoomMessage(Long roomId, Long messageId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        ChatMessage message = repository.findByIdAndClassroomId(messageId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("ChatMessage", messageId));
        boolean isAuthor = Objects.equals(message.getSender().getId(), actor.getUser().getId());
        boolean isRoomCr = actor.getRole() == RoleName.CR;
        boolean isAdmin = actor.getUser().hasRole(RoleName.ADMIN);
        if (!isAuthor && !isRoomCr && !isAdmin) {
            throw new ForbiddenOperationException("Only the sender, classroom CR, or an ADMIN can delete this message");
        }
        message.setDeleted(true);
        repository.save(message);
        messagingTemplate.convertAndSend("/topic/classrooms/" + roomId + "/chat", ChatMapper.toResponse(message));
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> history(Instant before, int size) {
        int boundedSize = Math.max(1, Math.min(size, 100));
        return repository.findNewestBefore(before, PageRequest.of(0, boundedSize)).stream()
                .map(ChatMapper::toResponse)
                .toList();
    }

    @Transactional
    public void delete(Long id) {
        ChatMessage message = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("ChatMessage", id));
        if (message.getClassroom() != null) {
            throw new ResourceNotFoundException("ChatMessage", id);
        }
        User actor = currentUser.get();
        boolean isAuthor = Objects.equals(message.getSender().getId(), actor.getId());
        boolean isAdmin = actor.hasRole(RoleName.ADMIN);
        if (!isAuthor && !isAdmin) {
            throw new ForbiddenOperationException("Only the sender or an ADMIN can delete this message");
        }
        message.setDeleted(true);
        repository.save(message);
        messagingTemplate.convertAndSend("/topic/class", ChatMapper.toResponse(message));
    }
}
