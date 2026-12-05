package edu.kuet.classsync.classroom.notification;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Classroom-scoped durable notifications feed. */
@RestController
@RequestMapping("/api/v1/classrooms/{roomId}/notifications")
public class ClassroomNotificationController {

    private final ClassroomNotificationService notifications;

    public ClassroomNotificationController(ClassroomNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public List<ClassroomNotificationResponse> list(@PathVariable Long roomId) {
        return notifications.listForMember(roomId);
    }
}
