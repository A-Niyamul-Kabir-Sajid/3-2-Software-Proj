package edu.kuet.classsync.chat.notify;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.classroom.notification.ClassroomNotificationCreatedEvent;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationResponse;
import edu.kuet.classsync.common.event.ContentPublishedEvent;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class WebSocketNotificationListenerTest {

    @Mock SimpMessagingTemplate messagingTemplate;

    WebSocketNotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new WebSocketNotificationListener(new WebSocketChannel(messagingTemplate));
    }

    @Test
    void publicClassroomNotification_broadcastsToClassroomTopic() {
        ClassroomNotificationResponse payload = new ClassroomNotificationResponse(
                11L, 3L, null, null, 1L, "CR", "NOTICE_PUBLISHED", "New notice", "Exam Friday", Instant.now());
        ClassroomNotificationCreatedEvent event = new ClassroomNotificationCreatedEvent(
                11L, 3L, null, "NOTICE_PUBLISHED", "New notice", "Exam Friday",
                false, List.of(), payload);

        listener.onClassroomNotification(event);

        verify(messagingTemplate).convertAndSend("/topic/classrooms/3/notifications", payload);
        verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any());
    }

    @Test
    void privateClassroomNotification_sendsOnlyToRecipientUserQueuesAndNeverToRoomTopic() {
        ClassroomNotificationResponse payload = new ClassroomNotificationResponse(
                12L, 3L, null, null, 2L, "Ana", "PRIVATE_COMMENT_POSTED",
                "Private discussion", "Ana: Secret subset", Instant.now());
        ClassroomNotificationCreatedEvent event = new ClassroomNotificationCreatedEvent(
                12L, 3L, null, "PRIVATE_COMMENT_POSTED", "Private discussion", "Ana: Secret subset",
                true, List.of("ben@kuet.ac.bd"), payload);

        listener.onClassroomNotification(event);

        verify(messagingTemplate).convertAndSendToUser("ben@kuet.ac.bd", "/queue/notifications", payload);
        verify(messagingTemplate, never()).convertAndSend(eq("/topic/classrooms/3/notifications"), any(Object.class));
    }

    @Test
    void legacyContentPublishedEvent_broadcastsToLegacyNotificationsTopic() {
        ContentPublishedEvent event = new ContentPublishedEvent(
                ContentPublishedEvent.ContentType.NOTICE, 1L, "Legacy", "CR");
        listener.onEvent(event);
        verify(messagingTemplate).convertAndSend("/topic/notifications", event);
    }
}
