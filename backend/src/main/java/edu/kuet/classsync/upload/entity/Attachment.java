package edu.kuet.classsync.upload.entity;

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

/** Metadata for a file uploaded by a teacher or CR. */
@Entity
@Table(name = "attachments")
public class Attachment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @Column(name = "original_name", nullable = false, length = 255)
    private String originalName;

    @Column(name = "stored_name", nullable = false, unique = true, length = 100)
    private String storedName;

    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_type", nullable = false, length = 20)
    private StorageType storageType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by_id", nullable = false)
    private User uploadedBy;

    @Column(name = "provider_file_id", length = 255)
    private String providerFileId;

    @Column(name = "provider_folder_id", length = 255)
    private String providerFolderId;

    @Column(name = "parent_item_type", length = 30)
    private String parentItemType;

    @Column(name = "parent_item_id")
    private Long parentItemId;

    @Column(name = "idempotency_key", length = 120)
    private String idempotencyKey;

    @Column(name = "external_sharing_note", length = 300)
    private String externalSharingNote;

    protected Attachment() { }

    public Attachment(String originalName, String storedName, String contentType,
                      long sizeBytes, StorageType storageType, User uploadedBy) {
        this(null, originalName, storedName, contentType, sizeBytes, storageType, uploadedBy);
    }

    public Attachment(Classroom classroom, String originalName, String storedName, String contentType,
                      long sizeBytes, StorageType storageType, User uploadedBy) {
        this.classroom = classroom;
        this.originalName = originalName;
        this.storedName = storedName;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.storageType = storageType;
        this.uploadedBy = uploadedBy;
    }

    public Classroom getClassroom() { return classroom; }

    public void setClassroom(Classroom classroom) { this.classroom = classroom; }

    public String getOriginalName() { return originalName; }

    public String getStoredName() { return storedName; }

    public String getContentType() { return contentType; }

    public long getSizeBytes() { return sizeBytes; }

    public StorageType getStorageType() { return storageType; }

    public User getUploadedBy() { return uploadedBy; }

    public String getProviderFileId() { return providerFileId; }

    public String getProviderFolderId() { return providerFolderId; }

    public String getParentItemType() { return parentItemType; }

    public Long getParentItemId() { return parentItemId; }

    public String getIdempotencyKey() { return idempotencyKey; }

    public String getExternalSharingNote() { return externalSharingNote; }

    public void bindDriveMetadata(String providerFileId, String providerFolderId, String externalSharingNote) {
        this.providerFileId = providerFileId;
        this.providerFolderId = providerFolderId;
        this.externalSharingNote = externalSharingNote;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public void assignParent(String parentItemType, Long parentItemId) {
        this.parentItemType = parentItemType;
        this.parentItemId = parentItemId;
    }

    public void clearParent() {
        this.parentItemType = null;
        this.parentItemId = null;
    }
}
