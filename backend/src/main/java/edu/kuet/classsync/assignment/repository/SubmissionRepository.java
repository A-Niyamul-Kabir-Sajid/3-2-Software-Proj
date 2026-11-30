package edu.kuet.classsync.assignment.repository;

import edu.kuet.classsync.assignment.entity.Submission;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    boolean existsByAssignmentIdAndStudentId(Long assignmentId, Long studentId);

    Optional<Submission> findByAssignmentIdAndStudentId(Long assignmentId, Long studentId);

    long countByAssignmentId(Long assignmentId);

    @EntityGraph(attributePaths = "student")
    List<Submission> findByAssignmentIdOrderByCompletedAtAsc(Long assignmentId);

    void deleteByAssignmentId(Long assignmentId);
}
