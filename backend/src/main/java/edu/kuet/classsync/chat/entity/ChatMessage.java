package edu.kuet.classsync.chat.entity;

import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** Persistent group chat message scoped to a classroom (or legacy room when {@code classroom} is null). */
@Entity
@Table(name = "chat_messages", indexes = {
    @Index(name = "idx_chat_messages_sent_at", columnList = "sent_at"),
    @Index(name = "idx_chat_messages_room_sent_at", columnList = "classroom_id,sent_at,id")
})
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @Column(nullable = false, length = 2000)
    private String content;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Column(nullable = false)
    private boolean deleted;

    @Column(name = "client_message_id", length = 96)
    private String clientMessageId;

    protected ChatMessage() { }

    public ChatMessage(User sender, String content) {
        this(null, sender, content, null);
    }

    public ChatMessage(Classroom classroom, User sender, String content, String clientMessageId) {
        this.classroom = classroom;
        this.sender = sender;
        this.content = content;
        this.sentAt = Instant.now();
        this.deleted = false;
        this.clientMessageId = clientMessageId;
    }

    public Long getId() { return id; }

    public void setId(Long id) { this.id = id; }

    public Classroom getClassroom() { return classroom; }

    public User getSender() { return sender; }

    public String getContent() { return content; }

    public Instant getSentAt() { return sentAt; }

    public boolean isDeleted() { return deleted; }

    public void setDeleted(boolean deleted) { this.deleted = deleted; }

    public String getClientMessageId() { return clientMessageId; }
}
