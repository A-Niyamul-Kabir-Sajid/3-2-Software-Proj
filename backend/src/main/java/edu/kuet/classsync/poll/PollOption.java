package edu.kuet.classsync.poll;

import edu.kuet.classsync.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Selectable choice belonging to a {@link Poll}. */
@Entity
@Table(name = "poll_options")
public class PollOption extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "poll_id", nullable = false)
    private Poll poll;

    @Column(nullable = false, length = 200)
    private String label;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected PollOption() { }

    public PollOption(Poll poll, String label, int sortOrder) {
        this.poll = poll;
        this.label = label;
        this.sortOrder = sortOrder;
    }

    public Poll getPoll() { return poll; }

    public String getLabel() { return label; }

    public int getSortOrder() { return sortOrder; }
}
