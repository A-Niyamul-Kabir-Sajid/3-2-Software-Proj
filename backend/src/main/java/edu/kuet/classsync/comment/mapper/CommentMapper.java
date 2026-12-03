package edu.kuet.classsync.comment.mapper;

import edu.kuet.classsync.comment.dto.CommentResponse;
import edu.kuet.classsync.comment.dto.CommentResponse.AuthorSummary;
import edu.kuet.classsync.comment.entity.Comment;

public final class CommentMapper {

    private CommentMapper() { }

    public static CommentResponse toResponse(Comment comment) {
        return new CommentResponse(
                comment.getId(),
                comment.getAssignment().getId(),
                new AuthorSummary(comment.getAuthor().getId(), comment.getAuthor().getName()),
                comment.getText(),
                comment.getVisibility(),
                comment.getCreatedAt());
    }
}
