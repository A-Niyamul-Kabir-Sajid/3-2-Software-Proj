package edu.kuet.classsync.form.repository;

import edu.kuet.classsync.form.entity.FormResponse;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FormResponseRepository extends JpaRepository<FormResponse, Long> {

    boolean existsByFormIdAndStudentId(Long formId, Long studentId);

    Optional<FormResponse> findByFormIdAndStudentId(Long formId, Long studentId);

    long countByFormId(Long formId);

    void deleteByFormId(Long formId);
}
