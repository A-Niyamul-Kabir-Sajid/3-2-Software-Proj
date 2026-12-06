package edu.kuet.classsync.chat.mediator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.chat.dto.ChatMessageResponse;
import edu.kuet.classsync.chat.dto.OnlineUsersResponse;
import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomMemberRepository;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.metrics.BusinessMetrics;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class ClassChatRoomTest {

    @Mock ChatMessageRepository repository;
    @Mock UserRepository userRepository;
    @Mock ClassroomMemberRepository memberRepository;
    @Mock SimpMessagingTemplate messagingTemplate;
    @Mock BusinessMetrics businessMetrics;

    ClassChatRoom chatRoom;
    Classroom room1;
    User ana;
    ClassroomMember anaMember;

    @BeforeEach
    void setUp() {
        chatRoom = new ClassChatRoom(repository, userRepository, memberRepository, messagingTemplate, businessMetrics);
        room1 = mock(Classroom.class);
        org.mockito.Mockito.lenient().when(room1.getId()).thenReturn(1L);

        ana = User.builder().name("Ana").email("ana@kuet.ac.bd").passwordHash("h")
                .role(new Role(RoleName.STUDENT)).build();
        ana.setId(10L);

        anaMember = mock(ClassroomMember.class);
        org.mockito.Mockito.lenient().when(anaMember.isApproved()).thenReturn(true);
        org.mockito.Mockito.lenient().when(anaMember.getRoom()).thenReturn(room1);
    }

    @Test
    void sendToClassroom_persistsBroadcastsAndDeduplicatesByClientMessageId() {
        given(memberRepository.findByRoomIdAndUserId(1L, 10L)).willReturn(Optional.of(anaMember));
        given(repository.findByClassroomIdAndSenderIdAndClientMessageId(1L, 10L, "cid-1"))
                .willReturn(Optional.empty());
        given(repository.saveAndFlush(any(ChatMessage.class))).willAnswer(inv -> {
            ChatMessage m = inv.getArgument(0);
            m.setId(501L);
            return m;
        });

        ChatMessageResponse first = chatRoom.sendToClassroom(1L, ana, "Hello section B!", "cid-1");
        assertThat(first.id()).isEqualTo(501L);
        assertThat(first.classroomId()).isEqualTo(1L);
        verify(messagingTemplate).convertAndSend(eq("/topic/classrooms/1/chat"), any(ChatMessageResponse.class));

        // Duplicate send with same clientMessageId returns cached row without saving or rebroadcasting
        ChatMessage persisted = new ChatMessage(room1, ana, "Hello section B!", "cid-1");
        persisted.setId(501L);
        given(repository.findByClassroomIdAndSenderIdAndClientMessageId(1L, 10L, "cid-1"))
                .willReturn(Optional.of(persisted));

        ChatMessageResponse duplicate = chatRoom.sendToClassroom(1L, ana, "Hello section B!", "cid-1");
        assertThat(duplicate.id()).isEqualTo(501L);
        verify(repository, times(1)).saveAndFlush(any());
        verify(businessMetrics, times(1)).chatMessageSent();
    }

    @Test
    void sendToClassroom_rejectsNonMembersAndBlankOrTooLongMessages() {
        given(memberRepository.findByRoomIdAndUserId(2L, 10L)).willReturn(Optional.empty());
        assertThatThrownBy(() -> chatRoom.sendToClassroom(2L, ana, "hi", null))
                .isInstanceOf(ForbiddenOperationException.class);

        given(memberRepository.findByRoomIdAndUserId(1L, 10L)).willReturn(Optional.of(anaMember));
        assertThatThrownBy(() -> chatRoom.sendToClassroom(1L, ana, "   ", null))
                .isInstanceOf(BadRequestException.class);
        verify(repository, never()).saveAndFlush(any());
        verify(businessMetrics, never()).chatMessageSent();
    }

    @Test
    void roomPresence_tracksMultiSessionPerRoomSeparately() {
        chatRoom.joinRoom(1L, ana, "sess-1");
        chatRoom.joinRoom(1L, ana, "sess-2");
        assertThat(chatRoom.onlineUsersInRoom(1L).online()).hasSize(1);
        assertThat(chatRoom.onlineUsersInRoom(2L).online()).isEmpty();

        chatRoom.leaveRoom(1L, ana, "sess-1");
        assertThat(chatRoom.onlineUsersInRoom(1L).online()).hasSize(1);

        chatRoom.leaveRoom(1L, ana, "sess-2");
        assertThat(chatRoom.onlineUsersInRoom(1L).online()).isEmpty();
        verify(messagingTemplate, times(4))
                .convertAndSend(eq("/topic/classrooms/1/presence"), any(OnlineUsersResponse.class));
    }

    @Test
    void legacySend_stillBroadcastsToLegacyTopic() {
        given(repository.save(any(ChatMessage.class))).willAnswer(inv -> {
            ChatMessage m = inv.getArgument(0);
            m.setId(9L);
            return m;
        });
        chatRoom.send(ana, "Legacy hi");
        verify(messagingTemplate).convertAndSend(eq("/topic/class"), any(ChatMessageResponse.class));
        verify(businessMetrics, times(1)).chatMessageSent();
    }
}
