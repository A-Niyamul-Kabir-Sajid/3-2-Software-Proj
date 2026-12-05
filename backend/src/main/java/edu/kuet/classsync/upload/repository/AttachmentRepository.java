package edu.kuet.classsync.upload.repository;

import edu.kuet.classsync.upload.entity.Attachment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    Optional<Attachment> findByStoredName(String storedName);

    Optional<Attachment> findByIdAndClassroomId(Long id, Long classroomId);

    Optional<Attachment> findByClassroomIdAndIdempotencyKey(Long classroomId, String idempotencyKey);

    @EntityGraph(attributePaths = "uploadedBy")
    List<Attachment> findByClassroomIdOrderByCreatedAtDescIdDesc(Long classroomId);
}
