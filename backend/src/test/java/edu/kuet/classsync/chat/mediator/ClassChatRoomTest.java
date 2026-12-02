package edu.kuet.classsync.chat.mediator;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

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

    private static User user() {
        return User.builder()
                .name("Chat User")
                .email("chat@test.local")
                .passwordHash("hash")
                .role(new Role(RoleName.STUDENT))
                .build();
    }
}
