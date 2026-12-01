package edu.kuet.classsync.assignment.repository;

import edu.kuet.classsync.assignment.entity.Assignment;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AssignmentRepository extends JpaRepository<Assignment, Long>, JpaSpecificationExecutor<Assignment> {

    boolean existsBySubjectId(Long subjectId);

    boolean existsByAttachmentId(Long attachmentId);

    boolean existsByAttachmentIdAndIdNot(Long attachmentId, Long id);

    @Override
    @EntityGraph(attributePaths = {"subject", "author", "attachment"})
    Page<Assignment> findAll(Specification<Assignment> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"subject", "author", "attachment"})
    Optional<Assignment> findDetailedById(Long id);
}
