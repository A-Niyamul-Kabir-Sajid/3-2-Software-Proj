package edu.kuet.classsync.chat.notify;

import edu.kuet.classsync.classroom.notification.ClassroomNotificationCreatedEvent;
import edu.kuet.classsync.common.event.ContentPublishedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class WebSocketNotificationListener {

    private final NotificationChannel channel;

    public WebSocketNotificationListener(NotificationChannel channel) {
        this.channel = channel;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEvent(ContentPublishedEvent event) {
        channel.notify(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onClassroomNotification(ClassroomNotificationCreatedEvent event) {
        channel.notifyClassroom(event);
    }
}
