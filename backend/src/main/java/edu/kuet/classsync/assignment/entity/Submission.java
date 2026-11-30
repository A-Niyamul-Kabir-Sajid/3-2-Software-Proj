package edu.kuet.classsync.assignment.entity;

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

/** Per-student completion record for an {@link Assignment}. */
@Entity
@Table(name = "submissions", uniqueConstraints = @UniqueConstraint(
        name = "uk_submissions_assignment_student",
        columnNames = {"assignment_id", "student_id"}))
public class Submission extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id", nullable = false)
    private Assignment assignment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(name = "completed_at", nullable = false)
    private Instant completedAt;

    protected Submission() { }

    public Submission(Assignment assignment, User student, Instant completedAt) {
        this.assignment = assignment;
        this.student = student;
        this.completedAt = completedAt != null ? completedAt : Instant.now();
    }

    public Assignment getAssignment() { return assignment; }

    public User getStudent() { return student; }

    public Instant getCompletedAt() { return completedAt; }
}
