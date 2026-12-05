package edu.kuet.classsync.upload.drive;

import edu.kuet.classsync.classroom.Classroom;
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
import java.time.Instant;

/** Single-use OAuth state binding a Google Drive consent flow to a classroom, CR, and mode. */
@Entity
@Table(name = "drive_oauth_states")
public class DriveOAuthState extends BaseEntity {

    @Column(name = "state_token", nullable = false, unique = true, length = 96)
    private String stateToken;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DriveOAuthMode mode;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean consumed = false;

    protected DriveOAuthState() { }

    public DriveOAuthState(String stateToken, Classroom classroom, User user, DriveOAuthMode mode, Instant expiresAt) {
        this.stateToken = stateToken;
        this.classroom = classroom;
        this.user = user;
        this.mode = mode;
        this.expiresAt = expiresAt;
    }

    public String getStateToken() { return stateToken; }
    public Classroom getClassroom() { return classroom; }
    public User getUser() { return user; }
    public DriveOAuthMode getMode() { return mode; }
    public Instant getExpiresAt() { return expiresAt; }
    public boolean isConsumed() { return consumed; }

    public void markConsumed() { this.consumed = true; }
}
