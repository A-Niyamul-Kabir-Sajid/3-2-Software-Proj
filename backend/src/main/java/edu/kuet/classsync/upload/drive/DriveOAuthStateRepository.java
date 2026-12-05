package edu.kuet.classsync.upload.drive;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DriveOAuthStateRepository extends JpaRepository<DriveOAuthState, Long> {

    @EntityGraph(attributePaths = {"classroom", "user"})
    Optional<DriveOAuthState> findByStateToken(String stateToken);
}
