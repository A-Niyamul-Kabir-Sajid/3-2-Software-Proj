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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** Per-classroom Google Drive OAuth binding, default target folder, and encrypted refresh credential. */
@Entity
@Table(name = "classroom_drive_connections")
public class ClassroomDriveConnection extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false, unique = true)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false)
    private User ownerUser;

    @Column(name = "connected_account_email", length = 255)
    private String connectedAccountEmail;

    @Column(name = "folder_id", length = 255)
    private String folderId;

    @Column(name = "folder_name", length = 255)
    private String folderName;

    @Column(name = "encrypted_refresh_token", columnDefinition = "TEXT")
    private String encryptedRefreshToken;

    @Column(name = "granted_scope", nullable = false, length = 255)
    private String grantedScope;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DriveConnectionStatus status;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "connected_at", nullable = false)
    private Instant connectedAt;

    protected ClassroomDriveConnection() { }

    public ClassroomDriveConnection(
            Classroom classroom,
            User ownerUser,
            String connectedAccountEmail,
            String encryptedRefreshToken,
            String grantedScope,
            DriveConnectionStatus status,
            Instant connectedAt) {
        this.classroom = classroom;
        this.ownerUser = ownerUser;
        this.connectedAccountEmail = connectedAccountEmail;
        this.encryptedRefreshToken = encryptedRefreshToken;
        this.grantedScope = grantedScope;
        this.status = status;
        this.connectedAt = connectedAt;
    }

    public Classroom getClassroom() { return classroom; }
    public User getOwnerUser() { return ownerUser; }
    public String getConnectedAccountEmail() { return connectedAccountEmail; }
    public String getFolderId() { return folderId; }
    public String getFolderName() { return folderName; }
    public String getEncryptedRefreshToken() { return encryptedRefreshToken; }
    public String getGrantedScope() { return grantedScope; }
    public DriveConnectionStatus getStatus() { return status; }
    public String getLastError() { return lastError; }
    public Instant getConnectedAt() { return connectedAt; }

    public void setOwnerUser(User ownerUser) { this.ownerUser = ownerUser; }
    public void setConnectedAccountEmail(String connectedAccountEmail) { this.connectedAccountEmail = connectedAccountEmail; }
    public void setFolder(String folderId, String folderName) { this.folderId = folderId; this.folderName = folderName; }
    public void setEncryptedRefreshToken(String encryptedRefreshToken) { this.encryptedRefreshToken = encryptedRefreshToken; }
    public void setGrantedScope(String grantedScope) { this.grantedScope = grantedScope; }
    public void setStatus(DriveConnectionStatus status) { this.status = status; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    public void setConnectedAt(Instant connectedAt) { this.connectedAt = connectedAt; }
}
