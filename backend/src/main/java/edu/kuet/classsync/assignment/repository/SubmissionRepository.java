package edu.kuet.classsync.assignment.repository;

import edu.kuet.classsync.assignment.entity.Submission;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    boolean existsByAssignmentIdAndStudentId(Long assignmentId, Long studentId);

    Optional<Submission> findByAssignmentIdAndStudentId(Long assignmentId, Long studentId);

    long countByAssignmentId(Long assignmentId);

    @EntityGraph(attributePaths = "student")
    List<Submission> findByAssignmentIdOrderByCompletedAtAsc(Long assignmentId);

    @Query("""
            SELECT s.assignment.id FROM Submission s
            WHERE s.student.id = :studentId AND s.assignment.id IN :assignmentIds
            """)
    Set<Long> findCompletedAssignmentIds(@Param("studentId") Long studentId,
                                         @Param("assignmentIds") Collection<Long> assignmentIds);

    @Query("""
            SELECT s.assignment.id, COUNT(s) FROM Submission s
            WHERE s.assignment.id IN :assignmentIds
            GROUP BY s.assignment.id
            """)
    List<Object[]> countGroupedByAssignmentId(@Param("assignmentIds") Collection<Long> assignmentIds);

    void deleteByAssignmentId(Long assignmentId);
}
