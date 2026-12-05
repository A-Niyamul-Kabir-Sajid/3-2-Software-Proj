package edu.kuet.classsync.assignment.entity;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.Classroom;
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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Course assignment tagged by {@link Subject}, with optional link or {@link Attachment}.
 * Built with the Builder pattern: {@code Assignment.builder().title(..).subject(..).author(..).build()}.
 */
@Entity
@Table(name = "assignments")
public class Assignment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subject_id")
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

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "assignment_sections",
            joinColumns = @JoinColumn(name = "assignment_id"),
            inverseJoinColumns = @JoinColumn(name = "section_id"))
    private Set<ClassSection> sections = new LinkedHashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "assignment_subjects",
            joinColumns = @JoinColumn(name = "assignment_id"),
            inverseJoinColumns = @JoinColumn(name = "subject_id"))
    private Set<Subject> subjects = new LinkedHashSet<>();

    protected Assignment() { }

    private Assignment(Builder b) {
        this.classroom = b.classroom;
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

    public Classroom getClassroom() { return classroom; }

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

    public Set<ClassSection> getSections() { return Set.copyOf(sections); }

    public void replaceSections(Collection<ClassSection> updated) {
        sections.clear();
        if (updated != null) {
            sections.addAll(updated);
        }
    }

    public Set<Subject> getSubjects() { return Set.copyOf(subjects); }

    public void replaceSubjects(Collection<Subject> updated) {
        subjects.clear();
        if (updated != null) {
            subjects.addAll(updated);
        }
    }

    /** Builder pattern: readable, validated construction of an {@link Assignment}. */
    public static final class Builder {
        private Classroom classroom;
        private String title;
        private String description;
        private Subject subject;
        private User author;
        private Instant dueAt;
        private String link;
        private Attachment attachment;
        private AssignmentStatus status = AssignmentStatus.DRAFT;

        private Builder() { }

        public Builder classroom(Classroom classroom) { this.classroom = classroom; return this; }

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
            if (classroom == null) {
                Objects.requireNonNull(subject, "subject is required");
            }
            Objects.requireNonNull(author, "author is required");
            return new Assignment(this);
        }
    }
}
