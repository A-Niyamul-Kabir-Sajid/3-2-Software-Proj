package edu.kuet.classsync.chat.notify;

import edu.kuet.classsync.common.event.ContentPublishedEvent;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
public class WebSocketChannel implements NotificationChannel {

    private final SimpMessagingTemplate messagingTemplate;

    public WebSocketChannel(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    public void notify(ContentPublishedEvent event) {
        messagingTemplate.convertAndSend("/topic/notifications", event);
    }
}
