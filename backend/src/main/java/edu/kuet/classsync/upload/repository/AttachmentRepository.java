package edu.kuet.classsync.upload.repository;

import edu.kuet.classsync.upload.entity.Attachment;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    Optional<Attachment> findByStoredName(String storedName);

    Optional<Attachment> findByIdAndClassroomId(Long id, Long classroomId);
}
