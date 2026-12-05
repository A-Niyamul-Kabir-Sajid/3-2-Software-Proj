package edu.kuet.classsync.routine.repository;

import edu.kuet.classsync.routine.entity.RoutineException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoutineExceptionRepository extends JpaRepository<RoutineException, Long> {

    @EntityGraph(attributePaths = {"slot", "overrideTeacher"})
    List<RoutineException> findByClassroomIdAndSectionIdAndExceptionDateBetween(
            Long classroomId, Long sectionId, LocalDate start, LocalDate end);

    Optional<RoutineException> findBySlotIdAndExceptionDate(Long slotId, LocalDate exceptionDate);

    Optional<RoutineException> findByIdAndClassroomId(Long id, Long classroomId);

    void deleteBySlotId(Long slotId);

    void deleteBySlotIdIn(Collection<Long> slotIds);
}
