package edu.kuet.classsync.chat.notify;

import edu.kuet.classsync.classroom.notification.ClassroomNotificationCreatedEvent;
import edu.kuet.classsync.common.event.ContentPublishedEvent;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/** Dispatches post-commit notifications to classroom topics or strictly to targeted private users. */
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

    @Override
    public void notifyClassroom(ClassroomNotificationCreatedEvent event) {
        if (event == null || event.payload() == null) {
            return;
        }
        if (event.privateTargeted()) {
            if (event.recipientEmails() != null) {
                for (String email : event.recipientEmails()) {
                    messagingTemplate.convertAndSendToUser(email, "/queue/notifications", event.payload());
                }
            }
            return;
        }
        messagingTemplate.convertAndSend(
                "/topic/classrooms/" + event.classroomId() + "/notifications",
                event.payload());
    }
}
