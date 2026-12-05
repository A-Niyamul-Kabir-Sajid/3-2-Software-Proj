package edu.kuet.classsync.comment.strategy;

import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Private teacher-only comments are visible only to the comment author,
 * teachers, the assignment author, or admins.
 */
@Component
public class TeacherOnlyVisibility implements CommentVisibilityStrategy {

    @Override
    public CommentVisibility supported() {
        return CommentVisibility.TEACHER_ONLY;
    }

    @Override
    public boolean canView(Comment comment, User viewer) {
        if (viewer == null) {
            return false;
        }
        if (!comment.getRecipients().isEmpty()) {
            if (comment.getAuthor() != null && Objects.equals(comment.getAuthor().getId(), viewer.getId())) {
                return true;
            }
            return comment.getRecipients().stream()
                    .anyMatch(recipient -> Objects.equals(recipient.getId(), viewer.getId()));
        }
        if (viewer.hasRole(RoleName.TEACHER) || viewer.hasRole(RoleName.ADMIN)) {
            return true;
        }
        if (Objects.equals(comment.getAuthor().getId(), viewer.getId())) {
            return true;
        }
        return comment.getAssignment() != null
                && Objects.equals(comment.getAssignment().getAuthor().getId(), viewer.getId());
    }
}
