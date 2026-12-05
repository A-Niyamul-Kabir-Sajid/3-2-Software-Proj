package edu.kuet.classsync.poll;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PollBallotRepository extends JpaRepository<PollBallot, Long> {

    @EntityGraph(attributePaths = {"option", "voter"})
    List<PollBallot> findByPollIdOrderByIdAsc(Long pollId);

    @EntityGraph(attributePaths = {"option", "voter"})
    List<PollBallot> findByPollIdIn(Collection<Long> pollIds);
}
