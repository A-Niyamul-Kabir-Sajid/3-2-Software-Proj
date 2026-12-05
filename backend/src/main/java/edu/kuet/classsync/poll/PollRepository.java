package edu.kuet.classsync.poll;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PollRepository extends JpaRepository<Poll, Long> {

    @EntityGraph(attributePaths = {"author", "sections", "subjects", "options"})
    List<Poll> findByClassroomIdOrderByIdDesc(Long classroomId);

    @EntityGraph(attributePaths = {"author", "sections", "subjects", "options"})
    Optional<Poll> findByIdAndClassroomId(Long id, Long classroomId);
}
