package edu.kuet.classsync.notice.entity;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Class announcement published by a CR or teacher. */
@Entity
@Table(name = "notices")
public class Notice extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    public boolean isLegacy() { return classroom == null; }

    public Notice(String title, String body, boolean pinned, User author, Classroom classroom) {
        this(title, body, pinned, author);
        this.classroom = classroom;
    }

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String body;

    @Column(nullable = false)
    private boolean pinned;

    @Column(nullable = false)
    private boolean archived = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "notice_sections",
            joinColumns = @JoinColumn(name = "notice_id"),
            inverseJoinColumns = @JoinColumn(name = "section_id"))
    private Set<ClassSection> sections = new LinkedHashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "notice_subjects",
            joinColumns = @JoinColumn(name = "notice_id"),
            inverseJoinColumns = @JoinColumn(name = "subject_id"))
    private Set<Subject> subjects = new LinkedHashSet<>();

    protected Notice() { }

    public Notice(String title, String body, boolean pinned, User author) {
        this.title = title;
        this.body = body;
        this.pinned = pinned;
        this.author = author;
    }

    public Classroom getClassroom() { return classroom; }

    public String getTitle() { return title; }

    public void setTitle(String title) { this.title = title; }

    public String getBody() { return body; }

    public void setBody(String body) { this.body = body; }

    public boolean isPinned() { return pinned; }

    public void setPinned(boolean pinned) { this.pinned = pinned; }

    public boolean isArchived() { return archived; }

    public void setArchived(boolean archived) { this.archived = archived; }

    public User getAuthor() { return author; }

    public void setAuthor(User author) { this.author = author; }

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
}
