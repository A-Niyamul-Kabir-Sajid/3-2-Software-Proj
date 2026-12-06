package edu.kuet.classsync.classroom;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

interface ClassroomRepository extends JpaRepository<Classroom, Long> {
    boolean existsByCreatorIdAndNameAndLegacyMarkerIsNull(Long creatorId, String name);
    Optional<Classroom> findFirstByCreatorIdAndNameAndLegacyMarkerIsNull(Long creatorId, String name);
    Optional<Classroom> findByLegacyMarker(String marker);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Classroom> findByStudentKey(String studentKey);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Classroom> findByTeacherKey(String teacherKey);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Classroom> findLockedById(Long id);
}
