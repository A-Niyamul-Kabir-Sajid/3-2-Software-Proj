package edu.kuet.classsync.comment.entity;

import edu.kuet.classsync.assignment.entity.Assignment;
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

/** Comment on an {@link Assignment}, visible either publicly or to teachers/author/admin only. */
@Entity
@Table(name = "comments")
public class Comment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id", nullable = false)
    private Assignment assignment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Column(nullable = false, length = 1000)
    private String text;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CommentVisibility visibility;

    protected Comment() { }

    public Comment(Assignment assignment, User author, String text, CommentVisibility visibility) {
        this.assignment = assignment;
        this.author = author;
        this.text = text;
        this.visibility = visibility;
    }

    public Assignment getAssignment() { return assignment; }

    public User getAuthor() { return author; }

    public String getText() { return text; }

    public CommentVisibility getVisibility() { return visibility; }
}
