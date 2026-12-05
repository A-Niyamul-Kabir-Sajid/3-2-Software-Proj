package edu.kuet.classsync.upload.drive;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassroomDriveConnectionRepository extends JpaRepository<ClassroomDriveConnection, Long> {

    @EntityGraph(attributePaths = {"classroom", "ownerUser"})
    Optional<ClassroomDriveConnection> findByClassroomId(Long classroomId);
}
