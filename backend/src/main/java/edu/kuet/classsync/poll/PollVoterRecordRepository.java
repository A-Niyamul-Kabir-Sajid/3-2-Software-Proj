package edu.kuet.classsync.poll;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PollVoterRecordRepository extends JpaRepository<PollVoterRecord, Long> {

    boolean existsByPollIdAndVoterId(Long pollId, Long voterId);

    long countByPollId(Long pollId);

    @Query("""
            SELECT r.poll.id FROM PollVoterRecord r
            WHERE r.voter.id = :voterId AND r.poll.id IN :pollIds
            """)
    Set<Long> findVotedPollIds(@Param("voterId") Long voterId, @Param("pollIds") Collection<Long> pollIds);

    @Query("""
            SELECT r.poll.id, COUNT(r) FROM PollVoterRecord r
            WHERE r.poll.id IN :pollIds
            GROUP BY r.poll.id
            """)
    List<Object[]> countGroupedByPollId(@Param("pollIds") Collection<Long> pollIds);
}
