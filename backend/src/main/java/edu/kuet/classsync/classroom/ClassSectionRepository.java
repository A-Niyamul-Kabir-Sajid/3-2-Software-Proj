package edu.kuet.classsync.classroom;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassSectionRepository extends JpaRepository<ClassSection, Long> {
    List<ClassSection> findByRoomIdOrderById(Long roomId);
    Optional<ClassSection> findByIdAndRoomId(Long id, Long roomId);
    boolean existsByRoomIdAndNameIgnoreCase(Long roomId, String name);
}
