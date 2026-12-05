package edu.kuet.classsync.comment.strategy;

import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.user.entity.User;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Explicit-recipient private comments are visible only to the comment author and named
 * recipients; assignment teacher ownership and CR/ADMIN roles do not implicitly grant access.
 */
@Component
public class PrivateVisibility implements CommentVisibilityStrategy {

    @Override
    public CommentVisibility supported() {
        return CommentVisibility.PRIVATE;
    }

    @Override
    public boolean canView(Comment comment, User viewer) {
        if (viewer == null || viewer.getId() == null) {
            return false;
        }
        if (comment.getAuthor() != null && Objects.equals(comment.getAuthor().getId(), viewer.getId())) {
            return true;
        }
        return comment.getRecipients().stream()
                .anyMatch(recipient -> Objects.equals(recipient.getId(), viewer.getId()));
    }
}
