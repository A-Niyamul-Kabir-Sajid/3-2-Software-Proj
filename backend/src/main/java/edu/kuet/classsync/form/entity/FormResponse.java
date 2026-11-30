package edu.kuet.classsync.form.entity;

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

/** Per-student submission tracking record for a {@link ClassForm}. */
@Entity
@Table(name = "form_responses", uniqueConstraints = @UniqueConstraint(
        name = "uk_form_responses_form_student",
        columnNames = {"form_id", "student_id"}))
public class FormResponse extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "form_id", nullable = false)
    private ClassForm form;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    protected FormResponse() { }

    public FormResponse(ClassForm form, User student, Instant submittedAt) {
        this.form = form;
        this.student = student;
        this.submittedAt = submittedAt != null ? submittedAt : Instant.now();
    }

    public ClassForm getForm() { return form; }

    public User getStudent() { return student; }

    public Instant getSubmittedAt() { return submittedAt; }
}
