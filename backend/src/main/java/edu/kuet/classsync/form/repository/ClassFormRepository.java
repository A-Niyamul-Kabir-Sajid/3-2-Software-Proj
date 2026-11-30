package edu.kuet.classsync.form.repository;

import edu.kuet.classsync.form.entity.ClassForm;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassFormRepository extends JpaRepository<ClassForm, Long> {
}
