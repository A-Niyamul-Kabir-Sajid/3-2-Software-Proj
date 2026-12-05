package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Typed directional link between two posts within the same classroom. */
@Entity
@Table(name = "post_references", uniqueConstraints = @UniqueConstraint(
        name = "uk_post_references_unique_edge",
        columnNames = {"classroom_id", "source_type", "source_id", "target_type", "target_id"}))
public class PostReference extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private FeedItemType sourceType;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    private FeedItemType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false)
    private User createdBy;

    protected PostReference() { }

    public PostReference(Classroom classroom, FeedItemType sourceType, Long sourceId,
                         FeedItemType targetType, Long targetId, User createdBy) {
        this.classroom = classroom;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.targetType = targetType;
        this.targetId = targetId;
        this.createdBy = createdBy;
    }

    public Classroom getClassroom() { return classroom; }

    public FeedItemType getSourceType() { return sourceType; }

    public Long getSourceId() { return sourceId; }

    public FeedItemType getTargetType() { return targetType; }

    public Long getTargetId() { return targetId; }

    public User getCreatedBy() { return createdBy; }
}
