package edu.kuet.classsync.classroom;

import edu.kuet.classsync.common.entity.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"room_id", "name"}))
public class ClassSection extends BaseEntity {
    @ManyToOne(optional = false)
    @JoinColumn(name = "room_id")
    Classroom room;
    @Column(nullable = false, length = 100)
    String name;

    protected ClassSection() {}
    ClassSection(Classroom room, String name) {
        this.room = room;
        this.name = name;
    }

    public Classroom getRoom() { return room; }

    public String getName() { return name; }
}
