package edu.kuet.classsync.form.repository;

import edu.kuet.classsync.form.entity.ClassForm;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ClassFormRepository extends JpaRepository<ClassForm, Long>, JpaSpecificationExecutor<ClassForm> {

    @Override
    @EntityGraph(attributePaths = "author")
    Page<ClassForm> findAll(Specification<ClassForm> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"author", "sections", "subjects"})
    List<ClassForm> findByClassroomIdOrderByIdDesc(Long classroomId);

    @EntityGraph(attributePaths = {"author", "sections", "subjects"})
    Optional<ClassForm> findByIdAndClassroomId(Long id, Long classroomId);
}
