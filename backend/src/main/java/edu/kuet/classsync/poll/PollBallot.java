package edu.kuet.classsync.poll;

import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Individual choice cast in a {@link Poll}. {@code voter} is always {@code null} for {@link PollIdentityMode#ANONYMOUS}
 * polls and populated only for {@link PollIdentityMode#NAMED} polls.
 */
@Entity
@Table(name = "poll_ballots")
public class PollBallot extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "poll_id", nullable = false)
    private Poll poll;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "option_id", nullable = false)
    private PollOption option;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voter_id")
    private User voter;

    protected PollBallot() { }

    public PollBallot(Poll poll, PollOption option, User voter) {
        this.poll = poll;
        this.option = option;
        this.voter = voter;
    }

    public Poll getPoll() { return poll; }

    public PollOption getOption() { return option; }

    public User getVoter() { return voter; }
}
