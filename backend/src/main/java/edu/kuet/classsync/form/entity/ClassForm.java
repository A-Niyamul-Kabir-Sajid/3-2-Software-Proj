package edu.kuet.classsync.form.entity;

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
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** External form link published by CR or teacher with an optional submission deadline. */
@Entity
@Table(name = "forms")
public class ClassForm extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(name = "deadline")
    private Instant deadline;

    @Column(nullable = false)
    private boolean archived = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "form_sections",
            joinColumns = @JoinColumn(name = "form_id"),
            inverseJoinColumns = @JoinColumn(name = "section_id"))
    private Set<ClassSection> sections = new LinkedHashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "form_subjects",
            joinColumns = @JoinColumn(name = "form_id"),
            inverseJoinColumns = @JoinColumn(name = "subject_id"))
    private Set<Subject> subjects = new LinkedHashSet<>();

    protected ClassForm() { }

    public ClassForm(String title, String description, String url, Instant deadline, User author) {
        this(null, title, description, url, deadline, author);
    }

    public ClassForm(Classroom classroom, String title, String description, String url, Instant deadline, User author) {
        this.classroom = classroom;
        this.title = title;
        this.description = description;
        this.url = url;
        this.deadline = deadline;
        this.author = author;
    }

    public Classroom getClassroom() { return classroom; }

    public String getTitle() { return title; }

    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }

    public void setDescription(String description) { this.description = description; }

    public String getUrl() { return url; }

    public void setUrl(String url) { this.url = url; }

    public Instant getDeadline() { return deadline; }

    public void setDeadline(Instant deadline) { this.deadline = deadline; }

    public boolean isArchived() { return archived; }

    public void setArchived(boolean archived) { this.archived = archived; }

    public User getAuthor() { return author; }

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
