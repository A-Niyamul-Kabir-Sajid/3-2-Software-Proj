package edu.kuet.classsync.comment.repository;

import edu.kuet.classsync.comment.entity.Comment;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    @EntityGraph(attributePaths = {"author", "assignment", "assignment.author"})
    List<Comment> findByAssignmentIdOrderByCreatedAtAsc(Long assignmentId);

    void deleteByAssignmentId(Long assignmentId);
}
