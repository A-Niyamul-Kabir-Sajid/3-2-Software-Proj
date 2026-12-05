package edu.kuet.classsync.routine.repository;

import edu.kuet.classsync.routine.entity.RoutineSlot;
import java.time.DayOfWeek;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoutineSlotRepository extends JpaRepository<RoutineSlot, Long> {

    boolean existsBySubjectId(Long subjectId);

    List<RoutineSlot> findByDay(DayOfWeek day);

    @EntityGraph(attributePaths = {"subject", "teacher", "classroom"})
    List<RoutineSlot> findAllByOrderByDayAscStartTimeAsc();

    @EntityGraph(attributePaths = {"subject", "teacher", "section", "classroom"})
    List<RoutineSlot> findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(Long classroomId, Long sectionId);

    @EntityGraph(attributePaths = {"subject", "teacher", "section"})
    List<RoutineSlot> findByClassroomIdAndSectionIdAndDay(Long classroomId, Long sectionId, DayOfWeek day);

    @EntityGraph(attributePaths = {"subject", "teacher", "section"})
    List<RoutineSlot> findByClassroomIdAndDay(Long classroomId, DayOfWeek day);

    @EntityGraph(attributePaths = {"subject", "teacher", "section"})
    List<RoutineSlot> findByClassroomIdOrderByDayAscStartTimeAsc(Long classroomId);

    @EntityGraph(attributePaths = {"subject", "teacher", "section", "classroom"})
    Optional<RoutineSlot> findByIdAndClassroomId(Long id, Long classroomId);
}
