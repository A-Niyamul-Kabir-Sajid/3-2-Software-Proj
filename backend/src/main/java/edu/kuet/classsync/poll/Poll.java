package edu.kuet.classsync.poll;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Classroom poll with immutable voter-identity and result-timing rules locked on publication. */
@Entity
@Table(name = "polls")
public class Poll extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Column(nullable = false, length = 300)
    private String question;

    @Enumerated(EnumType.STRING)
    @Column(name = "identity_mode", nullable = false, updatable = false, length = 20)
    private PollIdentityMode identityMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "result_visibility", nullable = false, updatable = false, length = 20)
    private PollResultVisibility resultVisibility;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PollStatus status = PollStatus.OPEN;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "poll_sections",
            joinColumns = @JoinColumn(name = "poll_id"),
            inverseJoinColumns = @JoinColumn(name = "section_id"))
    private Set<ClassSection> sections = new LinkedHashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "poll_subjects",
            joinColumns = @JoinColumn(name = "poll_id"),
            inverseJoinColumns = @JoinColumn(name = "subject_id"))
    private Set<Subject> subjects = new LinkedHashSet<>();

    @OneToMany(mappedBy = "poll", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC, id ASC")
    private List<PollOption> options = new ArrayList<>();

    protected Poll() { }

    public Poll(Classroom classroom, User author, String question,
                PollIdentityMode identityMode, PollResultVisibility resultVisibility) {
        this.classroom = classroom;
        this.author = author;
        this.question = question;
        this.identityMode = identityMode;
        this.resultVisibility = resultVisibility;
        this.status = PollStatus.OPEN;
    }

    public void addOption(PollOption option) {
        options.add(option);
    }

    public Classroom getClassroom() { return classroom; }

    public User getAuthor() { return author; }

    public String getQuestion() { return question; }

    public PollIdentityMode getIdentityMode() { return identityMode; }

    public PollResultVisibility getResultVisibility() { return resultVisibility; }

    public PollStatus getStatus() { return status; }

    public void setStatus(PollStatus status) { this.status = status; }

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

    public List<PollOption> getOptions() { return List.copyOf(options); }
}
