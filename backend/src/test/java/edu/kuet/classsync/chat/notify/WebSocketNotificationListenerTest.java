package edu.kuet.classsync.chat.notify;

import static org.mockito.Mockito.verify;

import edu.kuet.classsync.common.event.ContentPublishedEvent;
import edu.kuet.classsync.common.event.ContentPublishedEvent.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class WebSocketNotificationListenerTest {

    @Mock SimpMessagingTemplate messagingTemplate;
    private WebSocketNotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new WebSocketNotificationListener(new WebSocketChannel(messagingTemplate));
    }

    @Test
    void onEvent_broadcastsToNotificationsTopic() {
        ContentPublishedEvent event =
                new ContentPublishedEvent(ContentType.NOTICE, 4L, "Exam update", "CR");

        listener.onEvent(event);

        verify(messagingTemplate).convertAndSend("/topic/notifications", event);
    }
}
