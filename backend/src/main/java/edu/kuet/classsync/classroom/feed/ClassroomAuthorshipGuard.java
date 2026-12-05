package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Enforces classroom authorship rules: teacher-authored coursework, attachments, tags, links,
 * and submissions are strictly locked to the authoring teacher (neither a CR nor another teacher
 * can mutate or inspect them).
 */
@Component
public class ClassroomAuthorshipGuard {

    private final ClassroomService classrooms;

    public ClassroomAuthorshipGuard(ClassroomService classrooms) {
        this.classrooms = classrooms;
    }

    public boolean isTeacherAuthor(Long roomId, User author) {
        return classrooms.findApprovedMember(roomId, author.getId())
                .map(m -> m.getRole() == RoleName.TEACHER)
                .orElseGet(() -> author.hasRole(RoleName.TEACHER));
    }

    public void requireCanModify(Long roomId, User author, ClassroomMember actor, String itemLabel) {
        if (Objects.equals(author.getId(), actor.getUser().getId())) {
            return;
        }
        if (isTeacherAuthor(roomId, author)) {
            throw new ForbiddenOperationException("Only the authoring teacher can modify this " + itemLabel);
        }
        if (actor.getRole() == RoleName.CR) {
            return;
        }
        throw new ForbiddenOperationException("Only classroom staff with edit permission can modify this " + itemLabel);
    }

    public void requireCanInspectResponses(Long roomId, User author, ClassroomMember actor, String responseLabel) {
        if (Objects.equals(author.getId(), actor.getUser().getId())) {
            return;
        }
        if (isTeacherAuthor(roomId, author)) {
            throw new ForbiddenOperationException("Only the authoring teacher can inspect " + responseLabel);
        }
        if (actor.getRole() == RoleName.CR) {
            return;
        }
        throw new ForbiddenOperationException("Classroom staff permission required to inspect " + responseLabel);
    }
}
