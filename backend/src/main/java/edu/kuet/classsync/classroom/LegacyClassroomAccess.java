package edu.kuet.classsync.classroom;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/** Existing content services use global authorities and exclusively serve the migrated classroom. */
@Service
public class LegacyClassroomAccess {
    private final ClassroomMemberRepository members;

    LegacyClassroomAccess(ClassroomMemberRepository members) {
        this.members = members;
    }

    public boolean allows(Authentication actor) {
        return actor != null && actor.isAuthenticated() &&
                members.findByRoomLegacyMarkerAndUserEmailAndApprovedTrue("original", actor.getName())
                    .filter(m -> actor.getAuthorities().stream().allMatch(a ->
                            a.getAuthority().equals("ROLE_STUDENT") || a.getAuthority().equals("ROLE_" + m.role.name())))
                    .isPresent();
    }
}
