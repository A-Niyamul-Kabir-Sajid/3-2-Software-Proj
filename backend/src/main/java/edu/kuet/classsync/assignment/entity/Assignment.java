package edu.kuet.classsync.assignment.entity;

import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

/**
 * Course assignment tagged by {@link Subject}, with optional link or {@link Attachment}.
 * Built with the Builder pattern: {@code Assignment.builder().title(..).subject(..).author(..).build()}.
 */
@Entity
@Table(name = "assignments")
public class Assignment extends BaseEntity {

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Column(name = "due_at")
    private Instant dueAt;

    @Column(length = 500)
    private String link;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attachment_id", unique = true)
    private Attachment attachment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssignmentStatus status = AssignmentStatus.DRAFT;

    protected Assignment() { }

    private Assignment(Builder b) {
        this.title = b.title;
        this.description = b.description;
        this.subject = b.subject;
        this.author = b.author;
        this.dueAt = b.dueAt;
        this.link = b.link;
        this.attachment = b.attachment;
        this.status = b.status != null ? b.status : AssignmentStatus.DRAFT;
    }

    public static Builder builder() { return new Builder(); }

    public String getTitle() { return title; }

    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }

    public void setDescription(String description) { this.description = description; }

    public Subject getSubject() { return subject; }

    public void setSubject(Subject subject) { this.subject = subject; }

    public User getAuthor() { return author; }

    public Instant getDueAt() { return dueAt; }

    public void setDueAt(Instant dueAt) { this.dueAt = dueAt; }

    public String getLink() { return link; }

    public void setLink(String link) { this.link = link; }

    public Attachment getAttachment() { return attachment; }

    public void setAttachment(Attachment attachment) { this.attachment = attachment; }

    public AssignmentStatus getStatus() { return status; }

    public void setStatus(AssignmentStatus status) { this.status = status; }

    /** Builder pattern: readable, validated construction of an {@link Assignment}. */
    public static final class Builder {
        private String title;
        private String description;
        private Subject subject;
        private User author;
        private Instant dueAt;
        private String link;
        private Attachment attachment;
        private AssignmentStatus status = AssignmentStatus.DRAFT;

        private Builder() { }

        public Builder title(String title) { this.title = title; return this; }

        public Builder description(String description) { this.description = description; return this; }

        public Builder subject(Subject subject) { this.subject = subject; return this; }

        public Builder author(User author) { this.author = author; return this; }

        public Builder dueAt(Instant dueAt) { this.dueAt = dueAt; return this; }

        public Builder link(String link) { this.link = link; return this; }

        public Builder attachment(Attachment attachment) { this.attachment = attachment; return this; }

        public Builder status(AssignmentStatus status) { this.status = status; return this; }

        public Assignment build() {
            Objects.requireNonNull(title, "title is required");
            Objects.requireNonNull(subject, "subject is required");
            Objects.requireNonNull(author, "author is required");
            return new Assignment(this);
        }
    }
}
