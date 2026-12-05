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
}
