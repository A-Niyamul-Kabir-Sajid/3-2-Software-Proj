package edu.kuet.classsync.rag.action;

import edu.kuet.classsync.user.entity.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantActionRepository extends JpaRepository<AssistantAction, Long> {

    List<AssistantAction> findAllByCreatedByAndStatusOrderByCreatedAtDesc(User createdBy, ActionStatus status);

    List<AssistantAction> findAllByClassroomIdAndCreatedByAndStatusOrderByCreatedAtDesc(
            Long classroomId, User createdBy, ActionStatus status);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<AssistantAction> findLockedById(Long id);

    Optional<AssistantAction> findByIdAndCreatedBy(Long id, User createdBy);

    Optional<AssistantAction> findByIdAndClassroomId(Long id, Long classroomId);
}
