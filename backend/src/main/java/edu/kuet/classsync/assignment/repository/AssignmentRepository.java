package edu.kuet.classsync.assignment.repository;

import edu.kuet.classsync.assignment.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    boolean existsBySubjectId(Long subjectId);

    boolean existsByAttachmentId(Long attachmentId);
}
