package edu.kuet.classsync.chat.mediator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.chat.dto.OnlineUsersResponse;
import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import java.security.Principal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@ExtendWith(MockitoExtension.class)
class ClassChatRoomTest {

    @Mock ChatMessageRepository repository;
    @Mock UserRepository userRepository;
    @Mock SimpMessagingTemplate messagingTemplate;
    @InjectMocks ClassChatRoom room;

    @Test
    void send_persistsAndBroadcasts() {
        User sender = user();
        sender.setId(7L);
        org.mockito.BDDMockito.given(repository.save(any(ChatMessage.class)))
                .willAnswer(invocation -> {
                    ChatMessage saved = invocation.getArgument(0);
                    saved.setId(11L);
                    return saved;
                });

        room.send(sender, "  Hello class  ");

        ArgumentCaptor<ChatMessage> captor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(repository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getContent()).isEqualTo("Hello class");
        verify(messagingTemplate).convertAndSend(
                org.mockito.ArgumentMatchers.eq("/topic/class"),
                (Object) org.mockito.ArgumentMatchers.any());
    }

    @Test
    void send_blankContent_throwsBadRequest() {
        assertThatThrownBy(() -> room.send(user(), "   "))
                .isInstanceOf(BadRequestException.class);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void disconnectingOneOfUsersMultipleSessionsKeepsUserOnline() {
        User user = user();
        user.setId(7L);
        Principal principal = user::getEmail;
        given(userRepository.findByEmail(user.getEmail())).willReturn(Optional.of(user));
        Message<byte[]> firstSession = sessionMessage(principal, "session-1");
        Message<byte[]> secondSession = sessionMessage(principal, "session-2");

        room.onConnected(new SessionConnectedEvent(this, firstSession, principal));
        room.onConnected(new SessionConnectedEvent(this, secondSession, principal));
        room.onDisconnected(new SessionDisconnectEvent(
                this, firstSession, "session-1", CloseStatus.NORMAL, principal));

        assertThat(room.onlineUsers().online()).containsExactly(
                new OnlineUsersResponse.OnlineUser(7L, "Chat User"));

        room.onDisconnected(new SessionDisconnectEvent(
                this, secondSession, "session-2", CloseStatus.NORMAL, principal));

        assertThat(room.onlineUsers().online()).isEmpty();
    }

    private static Message<byte[]> sessionMessage(Principal principal, String sessionId) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECTED);
        accessor.setSessionId(sessionId);
        accessor.setUser(principal);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private static User user() {
        return User.builder()
                .name("Chat User")
                .email("chat@test.local")
                .passwordHash("hash")
                .role(new Role(RoleName.STUDENT))
                .build();
    }
}
