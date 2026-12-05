package edu.kuet.classsync.comment.strategy;

import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.user.entity.User;

/** Strategy pattern determining whether a viewer can see a {@link Comment}. */
public interface CommentVisibilityStrategy {

    CommentVisibility supported();

    boolean canView(Comment comment, User viewer);
}
