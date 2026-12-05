package edu.kuet.classsync.form.repository;

import edu.kuet.classsync.form.entity.FormResponse;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FormResponseRepository extends JpaRepository<FormResponse, Long> {

    boolean existsByFormIdAndStudentId(Long formId, Long studentId);

    Optional<FormResponse> findByFormIdAndStudentId(Long formId, Long studentId);

    long countByFormId(Long formId);

    @EntityGraph(attributePaths = "student")
    List<FormResponse> findByFormIdOrderBySubmittedAtAsc(Long formId);

    @Query("""
            SELECT r.form.id FROM FormResponse r
            WHERE r.student.id = :studentId AND r.form.id IN :formIds
            """)
    Set<Long> findSubmittedFormIds(@Param("studentId") Long studentId,
                                   @Param("formIds") Collection<Long> formIds);

    @Query("""
            SELECT r.form.id, COUNT(r) FROM FormResponse r
            WHERE r.form.id IN :formIds
            GROUP BY r.form.id
            """)
    List<Object[]> countGroupedByFormId(@Param("formIds") Collection<Long> formIds);

    void deleteByFormId(Long formId);
}
