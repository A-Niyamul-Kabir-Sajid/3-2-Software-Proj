package edu.kuet.classsync.classroom.notification;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassroomNotificationRepository extends JpaRepository<ClassroomNotification, Long> {

    @EntityGraph(attributePaths = {"section", "actor", "recipients"})
    List<ClassroomNotification> findByClassroomIdOrderByCreatedAtDescIdDesc(Long classroomId);

    @EntityGraph(attributePaths = {"section", "actor", "recipients"})
    List<ClassroomNotification> findByClassroomIdAndIdGreaterThanOrderByIdAsc(Long classroomId, Long afterId);

    @EntityGraph(attributePaths = {"section", "actor", "recipients"})
    Optional<ClassroomNotification> findByDedupeKey(String dedupeKey);
}
