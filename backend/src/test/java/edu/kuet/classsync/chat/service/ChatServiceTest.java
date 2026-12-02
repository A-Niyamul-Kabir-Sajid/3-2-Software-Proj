package edu.kuet.classsync.chat.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock ChatMessageRepository repository;
    @Mock CurrentUserProvider currentUser;
    @Mock SimpMessagingTemplate messagingTemplate;
    @InjectMocks ChatService service;

    @Test
    void delete_byNonSender_throwsForbidden() {
        User sender = user("sender", RoleName.STUDENT);
        sender.setId(1L);
        User actor = user("actor", RoleName.STUDENT);
        actor.setId(2L);
        ChatMessage message = new ChatMessage(sender, "Hello");
        message.setId(10L);

        given(repository.findById(10L)).willReturn(Optional.of(message));
        given(currentUser.get()).willReturn(actor);

        assertThatThrownBy(() -> service.delete(10L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void delete_bySender_softDeletesAndBroadcasts() {
        User sender = user("sender", RoleName.STUDENT);
        sender.setId(1L);
        ChatMessage message = new ChatMessage(sender, "Hello");
        message.setId(10L);

        given(repository.findById(10L)).willReturn(Optional.of(message));
        given(currentUser.get()).willReturn(sender);

        service.delete(10L);

        org.assertj.core.api.Assertions.assertThat(message.isDeleted()).isTrue();
        verify(messagingTemplate).convertAndSend(
                "/topic/class",
                java.util.Map.of("type", "DELETED", "id", 10L));
    }

    private static User user(String name, RoleName roleName) {
        return User.builder()
                .name(name)
                .email(name + "@test.local")
                .passwordHash("hash")
                .role(new Role(roleName))
                .build();
    }
}
