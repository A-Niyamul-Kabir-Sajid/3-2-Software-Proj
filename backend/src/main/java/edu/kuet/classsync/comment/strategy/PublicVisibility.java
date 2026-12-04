package edu.kuet.classsync.comment.strategy;

import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.user.entity.User;
import org.springframework.stereotype.Component;

/** Public comments are visible to any authenticated user. */
@Component
public class PublicVisibility implements CommentVisibilityStrategy {

    @Override
    public CommentVisibility supported() {
        return CommentVisibility.PUBLIC;
    }

    @Override
    public boolean canView(Comment comment, User viewer) {
        return true;
    }
}
