package edu.kuet.classsync.routine.history;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoutineChanges extends JpaRepository<RoutineChange,Long> {
    List<RoutineChange> findByOperationIdOrderByIdAsc(java.util.UUID operationId);
    List<RoutineChange> findByRoomIdAndActorIdOrderByIdDesc(Long roomId, Long actorId);
    Optional<RoutineChange> findFirstByRoomIdAndActorIdAndStateOrderByIdDesc(Long roomId, Long actorId, RoutineChange.State state);
    List<RoutineChange> findBySlotIdAndStateOrderByIdAsc(Long slotId, RoutineChange.State state);
    boolean existsBySlotIdAndStateAndIdGreaterThan(Long slotId, RoutineChange.State state, Long id);
}
