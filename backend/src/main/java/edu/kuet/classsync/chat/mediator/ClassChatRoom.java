package edu.kuet.classsync.chat.mediator;

import edu.kuet.classsync.chat.dto.ChatMessageResponse;
import edu.kuet.classsync.chat.dto.OnlineUsersResponse;
import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.mapper.ChatMapper;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomMemberLeftEvent;
import edu.kuet.classsync.classroom.ClassroomMemberRepository;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.metrics.BusinessMetrics;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import java.security.Principal;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

/** Mediator coordinating classroom-scoped live chat messages, deduplication, and room-isolated online presence. */
@Component
public class ClassChatRoom implements ChatMediator {

    private static final Pattern ROOM_PRESENCE_TOPIC = Pattern.compile("^/topic/classrooms/(\\d+)/presence$");

    private final ChatMessageRepository repository;
    private final UserRepository userRepository;
    private final ClassroomMemberRepository memberRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final BusinessMetrics businessMetrics;

    private final Map<Long, Map<Long, Presence>> roomPresence = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Long>> sessionSubRooms = new ConcurrentHashMap<>();
    private final Map<Long, Presence> legacyOnlineUsers = new ConcurrentHashMap<>();

    public ClassChatRoom(
            ChatMessageRepository repository,
            UserRepository userRepository,
            ClassroomMemberRepository memberRepository,
            SimpMessagingTemplate messagingTemplate,
            BusinessMetrics businessMetrics) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.memberRepository = memberRepository;
        this.messagingTemplate = messagingTemplate;
        this.businessMetrics = businessMetrics;
    }

    @Override
    @Transactional
    public ChatMessageResponse sendToClassroom(Long roomId, User sender, String content, String clientMessageId) {
        ClassroomMember member = memberRepository.findByRoomIdAndUserId(roomId, sender.getId())
                .filter(ClassroomMember::isApproved)
                .orElseThrow(() -> new ForbiddenOperationException("Approved classroom membership required"));
        Classroom room = member.getRoom();

        if (content == null || content.isBlank()) {
            throw new BadRequestException("Chat message must not be blank");
        }
        String trimmed = content.trim();
        if (trimmed.length() > 2000) {
            throw new BadRequestException("Chat message must not exceed 2000 characters");
        }

        String normalizedClientId = clientMessageId == null || clientMessageId.isBlank()
                ? null : clientMessageId.trim();
        if (normalizedClientId != null) {
            var existing = repository.findByClassroomIdAndSenderIdAndClientMessageId(
                    roomId, sender.getId(), normalizedClientId);
            if (existing.isPresent()) {
                return ChatMapper.toResponse(existing.get());
            }
        }

        ChatMessage saved = repository.saveAndFlush(new ChatMessage(room, sender, trimmed, normalizedClientId));
        businessMetrics.chatMessageSent();
        ChatMessageResponse response = ChatMapper.toResponse(saved);
        messagingTemplate.convertAndSend("/topic/classrooms/" + roomId + "/chat", response);
        return response;
    }

    public void joinRoom(Long roomId, User user, String sessionId) {
        Map<Long, Presence> map = roomPresence.computeIfAbsent(roomId, ignored -> new ConcurrentHashMap<>());
        map.compute(user.getId(), (id, existing) -> {
            Presence current = existing == null
                    ? new Presence(new OnlineUsersResponse.OnlineUser(id, user.getName()))
                    : existing;
            current.sessions().add(sessionId);
            return current;
        });
        broadcastRoomPresence(roomId);
    }

    public void leaveRoom(Long roomId, User user, String sessionId) {
        Map<Long, Presence> map = roomPresence.get(roomId);
        if (map == null) {
            return;
        }
        map.computeIfPresent(user.getId(), (id, existing) -> {
            existing.sessions().remove(sessionId);
            return existing.sessions().isEmpty() ? null : existing;
        });
        broadcastRoomPresence(roomId);
    }

    @Override
    public OnlineUsersResponse onlineUsersInRoom(Long roomId) {
        Map<Long, Presence> map = roomPresence.getOrDefault(roomId, Map.of());
        return new OnlineUsersResponse(map.values().stream()
                .map(Presence::user)
                .sorted(Comparator.comparing(OnlineUsersResponse.OnlineUser::id))
                .toList());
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
        businessMetrics.chatMessageSent();
        ChatMessageResponse response = ChatMapper.toResponse(saved);
        messagingTemplate.convertAndSend("/topic/class", response);
    }

    @Override
    public void join(User user) {
        legacyOnlineUsers.compute(user.getId(), (id, presence) -> {
            Presence current = presence == null
                    ? new Presence(new OnlineUsersResponse.OnlineUser(id, user.getName()))
                    : presence;
            current.sessions().add(UUID.randomUUID().toString());
            return current;
        });
        messagingTemplate.convertAndSend("/topic/presence", onlineUsers());
    }

    @Override
    public void leave(User user) {
        legacyOnlineUsers.remove(user.getId());
        messagingTemplate.convertAndSend("/topic/presence", onlineUsers());
    }

    @Override
    public OnlineUsersResponse onlineUsers() {
        return new OnlineUsersResponse(legacyOnlineUsers.values().stream()
                .map(Presence::user)
                .sorted(Comparator.comparing(OnlineUsersResponse.OnlineUser::id))
                .toList());
    }

    private void broadcastRoomPresence(Long roomId) {
        messagingTemplate.convertAndSend("/topic/classrooms/" + roomId + "/presence", onlineUsersInRoom(roomId));
    }

    @EventListener
    public void onSubscribed(SessionSubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String dest = accessor.getDestination();
        String sessionId = accessor.getSessionId();
        User user = userFromPrincipal(accessor.getUser());
        if (dest == null || sessionId == null || user == null) {
            return;
        }
        Matcher m = ROOM_PRESENCE_TOPIC.matcher(dest);
        if (m.matches()) {
            Long roomId = Long.valueOf(m.group(1));
            boolean approved = memberRepository.findByRoomIdAndUserId(roomId, user.getId())
                    .map(ClassroomMember::isApproved)
                    .orElse(false);
            if (!approved) {
                return;
            }
            String subId = accessor.getSubscriptionId() != null ? accessor.getSubscriptionId() : dest;
            sessionSubRooms.computeIfAbsent(sessionId, ignored -> new ConcurrentHashMap<>()).put(subId, roomId);
            joinRoom(roomId, user, sessionId);
        }
    }

    @EventListener
    public void onUnsubscribed(SessionUnsubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = accessor.getSessionId();
        String subId = accessor.getSubscriptionId();
        User user = userFromPrincipal(accessor.getUser());
        if (sessionId == null || subId == null || user == null) {
            return;
        }
        Map<String, Long> subs = sessionSubRooms.get(sessionId);
        if (subs != null) {
            Long roomId = subs.remove(subId);
            if (roomId != null) {
                leaveRoom(roomId, user, sessionId);
            }
        }
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = accessor.getSessionId();
        User user = userFromPrincipal(accessor.getUser());
        if (user == null) {
            user = userFromPrincipal(event.getUser());
        }
        if (sessionId == null || user == null) {
            return;
        }
        Map<String, Long> subs = sessionSubRooms.remove(sessionId);
        if (subs != null) {
            for (Long roomId : Set.copyOf(subs.values())) {
                leaveRoom(roomId, user, sessionId);
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMemberLeft(ClassroomMemberLeftEvent event) {
        Map<Long, Presence> map = roomPresence.get(event.roomId());
        if (map != null && map.remove(event.userId()) != null) {
            broadcastRoomPresence(event.roomId());
        }
    }

    private User userFromPrincipal(Principal principal) {
        if (principal == null) {
            return null;
        }
        return userRepository.findByEmail(principal.getName()).orElse(null);
    }

    private record Presence(OnlineUsersResponse.OnlineUser user, Set<String> sessions) {
        private Presence(OnlineUsersResponse.OnlineUser user) {
            this(user, ConcurrentHashMap.newKeySet());
        }
    }
}
