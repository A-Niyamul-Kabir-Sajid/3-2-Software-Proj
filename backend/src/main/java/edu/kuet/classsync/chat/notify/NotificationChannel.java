package edu.kuet.classsync.chat.notify;

import edu.kuet.classsync.classroom.notification.ClassroomNotificationCreatedEvent;
import edu.kuet.classsync.common.event.ContentPublishedEvent;

public interface NotificationChannel {

    void notify(ContentPublishedEvent event);

    void notifyClassroom(ClassroomNotificationCreatedEvent event);
}
