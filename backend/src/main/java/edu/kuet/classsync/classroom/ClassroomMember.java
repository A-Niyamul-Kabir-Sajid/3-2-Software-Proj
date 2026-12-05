package edu.kuet.classsync.classroom;

import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.*;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"room_id", "user_id"}))
public class ClassroomMember extends BaseEntity {
    @ManyToOne(optional = false)
    @JoinColumn(name = "room_id")
    Classroom room;
    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    User user;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    RoleName role;
    @Column(nullable = false)
    boolean approved;
    @ManyToOne
    ClassSection section;

    protected ClassroomMember() {}
    ClassroomMember(Classroom room, User user, RoleName role, boolean approved) {
        this.room = room;
        this.user = user;
        this.role = role;
        this.approved = approved;
    }

    public Classroom getRoom() { return room; }

    public User getUser() { return user; }

    public RoleName getRole() { return role; }

    public boolean isApproved() { return approved; }

    public ClassSection getSection() { return section; }
    void setSection(ClassSection section) { this.section = section; }
}
