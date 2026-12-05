package edu.kuet.classsync.classroom;

import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
public class Classroom extends BaseEntity {
    @Column(nullable = false, length = 100)
    String name;
    // Only the one-time migration may designate the historical classroom.
    @Column(unique = true)
    String legacyMarker;
    @Column(nullable = false, unique = true, length = 36)
    String studentKey;
    @Column(unique = true)
    String teacherKey;
    java.time.Instant teacherKeyExpires;
    @ManyToOne(optional = false)
    User creator;

    protected Classroom() {}
    Classroom(String name, User creator) {
        this.name = name;
        this.creator = creator;
        this.studentKey = UUID.randomUUID().toString();
    }

    public String getName() { return name; }
    String getLegacyMarker() { return legacyMarker; }
}
