package edu.kuet.classsync.comment.entity;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.common.entity.BaseEntity;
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
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Comment on an {@link Assignment}, supporting flat legacy comments and E13 threaded
 * classroom discussions with parent links and explicit recipient membership.
 */
@Entity
@Table(name = "comments")
public class Comment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id", nullable = false)
    private Assignment assignment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_comment_id")
    private Comment parent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Column(nullable = false, length = 1000)
    private String text;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CommentVisibility visibility;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "comment_recipients",
            joinColumns = @JoinColumn(name = "comment_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<User> recipients = new LinkedHashSet<>();

    protected Comment() { }

    public Comment(Assignment assignment, User author, String text, CommentVisibility visibility) {
        this.assignment = assignment;
        this.author = author;
        this.text = text;
        this.visibility = visibility;
    }

    public Comment(Classroom classroom, Assignment assignment, Comment parent, User author,
                   String text, CommentVisibility visibility, Collection<User> recipients) {
        this.classroom = classroom;
        this.assignment = assignment;
        this.parent = parent;
        this.author = author;
        this.text = text;
        this.visibility = visibility;
        replaceRecipients(recipients);
    }

    public Classroom getClassroom() { return classroom; }

    public Assignment getAssignment() { return assignment; }

    public Comment getParent() { return parent; }

    public void clearParent() { this.parent = null; }

    public User getAuthor() { return author; }

    public String getText() { return text; }

    public CommentVisibility getVisibility() { return visibility; }

    public Set<User> getRecipients() {
        return Collections.unmodifiableSet(recipients);
    }

    public void replaceRecipients(Collection<User> next) {
        this.recipients.clear();
        if (next != null) {
            this.recipients.addAll(next);
        }
    }
}
