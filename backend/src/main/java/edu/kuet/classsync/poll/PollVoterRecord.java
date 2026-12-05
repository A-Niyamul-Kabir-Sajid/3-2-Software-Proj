package edu.kuet.classsync.poll;

import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * Tracks voting eligibility per student without storing which option was selected,
 * keeping anonymous ballot choices physically separate from voter identity.
 */
@Entity
@Table(name = "poll_voter_records", uniqueConstraints = @UniqueConstraint(
        name = "uk_poll_voter_records_poll_voter",
        columnNames = {"poll_id", "voter_id"}))
public class PollVoterRecord extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "poll_id", nullable = false)
    private Poll poll;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "voter_id", nullable = false)
    private User voter;

    @Column(name = "voted_at", nullable = false)
    private Instant votedAt;

    protected PollVoterRecord() { }

    public PollVoterRecord(Poll poll, User voter, Instant votedAt) {
        this.poll = poll;
        this.voter = voter;
        this.votedAt = votedAt != null ? votedAt : Instant.now();
    }

    public Poll getPoll() { return poll; }

    public User getVoter() { return voter; }

    public Instant getVotedAt() { return votedAt; }
}
