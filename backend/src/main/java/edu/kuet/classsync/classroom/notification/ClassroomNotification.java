package edu.kuet.classsync.classroom.notification;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Durable classroom notification persisted alongside committed classroom changes. */
@Entity
@Table(name = "classroom_notifications")
public class ClassroomNotification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "section_id")
    private ClassSection section;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    private User actor;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(nullable = false, length = 180)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "dedupe_key", nullable = false, unique = true, length = 120)
    private String dedupeKey;

    @Column(name = "private_targeted", nullable = false)
    private boolean privateTargeted = false;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "classroom_notification_recipients",
            joinColumns = @JoinColumn(name = "notification_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<User> recipients = new LinkedHashSet<>();

    protected ClassroomNotification() { }

    public ClassroomNotification(
            Classroom classroom,
            ClassSection section,
            User actor,
            String eventType,
            String title,
            String message,
            String dedupeKey) {
        this.classroom = classroom;
        this.section = section;
        this.actor = actor;
        this.eventType = eventType;
        this.title = title;
        this.message = message;
        this.dedupeKey = dedupeKey;
    }

    public Classroom getClassroom() { return classroom; }
    public ClassSection getSection() { return section; }
    public User getActor() { return actor; }
    public String getEventType() { return eventType; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getDedupeKey() { return dedupeKey; }
    public boolean isPrivateTargeted() { return privateTargeted; }
    public Set<User> getRecipients() { return Set.copyOf(recipients); }

    public void markPrivateRecipients(Collection<User> targetUsers) {
        this.privateTargeted = true;
        this.recipients.clear();
        if (targetUsers != null) {
            this.recipients.addAll(targetUsers);
        }
    }
}
