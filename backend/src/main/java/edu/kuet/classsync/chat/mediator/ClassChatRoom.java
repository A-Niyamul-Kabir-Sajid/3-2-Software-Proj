package edu.kuet.classsync.chat.mediator;

import edu.kuet.classsync.chat.dto.ChatMessageResponse;
import edu.kuet.classsync.chat.dto.OnlineUsersResponse;
import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.mapper.ChatMapper;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import java.security.Principal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
public class ClassChatRoom implements ChatMediator {

    private final ChatMessageRepository repository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final Map<Long, OnlineUsersResponse.OnlineUser> onlineUsers = new ConcurrentHashMap<>();

    public ClassChatRoom(ChatMessageRepository repository, UserRepository userRepository,
                         SimpMessagingTemplate messagingTemplate) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    @Transactional
    public void send(User sender, String content) {
        if (content == null || content.isBlank()) {
            throw new BadRequestException("Chat message must not be blank");
        }
        String trimmed = content.trim();
        if (trimmed.length() > 2000) {
            throw new BadRequestException("Chat message must not exceed 2000 characters");
        }
        ChatMessage saved = repository.save(new ChatMessage(sender, trimmed));
        ChatMessageResponse response = ChatMapper.toResponse(saved);
        messagingTemplate.convertAndSend("/topic/class", response);
    }

    @Override
    public void join(User user) {
        onlineUsers.put(user.getId(), new OnlineUsersResponse.OnlineUser(user.getId(), user.getName()));
        broadcastPresence();
    }

    @Override
    public void leave(User user) {
        onlineUsers.remove(user.getId());
        broadcastPresence();
    }

    @Override
    public OnlineUsersResponse onlineUsers() {
        return new OnlineUsersResponse(onlineUsers.values().stream()
                .sorted(java.util.Comparator.comparing(OnlineUsersResponse.OnlineUser::id))
                .toList());
    }

    private void broadcastPresence() {
        messagingTemplate.convertAndSend("/topic/presence", onlineUsers());
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        User user = userFromPrincipal(event.getUser());
        if (user != null) {
            join(user);
        }
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        User user = userFromPrincipal(accessor.getUser());
        if (user == null) {
            user = userFromPrincipal(event.getUser());
        }
        if (user != null) {
            leave(user);
        }
    }

    private User userFromPrincipal(Principal principal) {
        if (principal == null) {
            return null;
        }
        return userRepository.findByEmail(principal.getName()).orElse(null);
    }
}
