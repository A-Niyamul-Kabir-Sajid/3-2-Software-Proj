package edu.kuet.classsync.classroom;

import edu.kuet.classsync.user.entity.User;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Represents the pre-E9 classroom when testing its existing content routes. */
@Component
public class LegacyRoomFixture {
    private final ClassroomRepository rooms;
    private final ClassroomMemberRepository members;
    LegacyRoomFixture(ClassroomRepository rooms, ClassroomMemberRepository members) {
        this.rooms = rooms;
        this.members = members;
    }
    @Transactional
    public void enroll(User user) {
        Classroom room = rooms.findByLegacyMarker("original").orElseGet(() -> {
            Classroom created = new Classroom("Legacy", user);
            created.legacyMarker = "original";
            return rooms.save(created);
        });
        if (members.findByRoomIdAndUserId(room.getId(), user.getId()).isEmpty()) {
            members.save(new ClassroomMember(room, user, user.getRoles().iterator().next().getName(), true));
        }
    }
}
