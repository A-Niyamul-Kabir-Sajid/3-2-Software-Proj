package edu.kuet.classsync.comment.repository;

import edu.kuet.classsync.comment.entity.Comment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    @EntityGraph(attributePaths = {"author", "assignment", "assignment.author", "recipients"})
    List<Comment> findByAssignmentIdOrderByCreatedAtAsc(Long assignmentId);

    @EntityGraph(attributePaths = {"author", "assignment", "assignment.author", "parent", "recipients"})
    List<Comment> findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(Long classroomId, Long assignmentId);

    @EntityGraph(attributePaths = {"author", "assignment", "assignment.author", "parent", "recipients"})
    List<Comment> findByClassroomIdAndAssignmentIdInOrderByCreatedAtAscIdAsc(
            Long classroomId, Collection<Long> assignmentIds);

    @EntityGraph(attributePaths = {"author", "assignment", "assignment.author", "parent", "recipients", "classroom"})
    Optional<Comment> findByIdAndClassroomId(Long id, Long classroomId);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Comment c set c.parent = null where c.assignment.id = :assignmentId")
    void clearParentsByAssignmentId(@Param("assignmentId") Long assignmentId);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Comment c set c.parent = null where c.id in :ids")
    void clearParentsByIdIn(@Param("ids") Collection<Long> ids);

    @Transactional
    void deleteByAssignmentId(Long assignmentId);
}
