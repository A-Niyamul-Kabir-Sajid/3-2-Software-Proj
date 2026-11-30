package edu.kuet.classsync.form.entity;

import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** External form link published by CR or teacher with an optional submission deadline. */
@Entity
@Table(name = "forms")
public class ClassForm extends BaseEntity {

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(name = "deadline")
    private Instant deadline;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    protected ClassForm() { }

    public ClassForm(String title, String description, String url, Instant deadline, User author) {
        this.title = title;
        this.description = description;
        this.url = url;
        this.deadline = deadline;
        this.author = author;
    }

    public String getTitle() { return title; }

    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }

    public void setDescription(String description) { this.description = description; }

    public String getUrl() { return url; }

    public void setUrl(String url) { this.url = url; }

    public Instant getDeadline() { return deadline; }

    public void setDeadline(Instant deadline) { this.deadline = deadline; }

    public User getAuthor() { return author; }
}
