package edu.kuet.classsync.upload.drive;

import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.common.exception.ServiceUnavailableException;
import edu.kuet.classsync.upload.drive.GoogleDriveClient.DriveUploadedFile;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.upload.entity.StorageType;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.upload.storage.FileStorage;
import java.io.IOException;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Google Drive implementation of {@link FileStorage} supporting per-classroom folder uploads,
 * bounded transient retries, expiry state persistence, and ClassSync-authorized downloads.
 */
@Component
public class GoogleDriveFileStorage implements FileStorage {

    private static final int MAX_UPLOAD_ATTEMPTS = 3;

    private final GoogleDriveClient driveClient;
    private final TokenEncryptor encryptor;
    private final ClassroomDriveConnectionRepository connectionRepository;
    private final ClassroomDriveStateWriter stateWriter;
    private final AttachmentRepository attachmentRepository;

    public GoogleDriveFileStorage(
            GoogleDriveClient driveClient,
            TokenEncryptor encryptor,
            ClassroomDriveConnectionRepository connectionRepository,
            ClassroomDriveStateWriter stateWriter,
            AttachmentRepository attachmentRepository) {
        this.driveClient = driveClient;
        this.encryptor = encryptor;
        this.connectionRepository = connectionRepository;
        this.stateWriter = stateWriter;
        this.attachmentRepository = attachmentRepository;
    }

    public DriveUploadedFile storeInClassroom(ClassroomDriveConnection conn, MultipartFile file, String storedName) {
        if (conn.getFolderId() == null || conn.getFolderId().isBlank()) {
            throw new BadRequestException("Configure a Google Drive folder in Settings -> Storage before uploading");
        }
        Long roomId = conn.getClassroom().getId();
        byte[] content = readBytes(file);
        String contentType = file.getContentType() != null && !file.getContentType().isBlank()
                ? file.getContentType() : "application/octet-stream";
        String targetName = file.getOriginalFilename() != null && !file.getOriginalFilename().isBlank()
                ? file.getOriginalFilename() : storedName;

        String accessToken = refreshAccessTokenOrMarkExpired(conn);
        DriveTransientException lastTransient = null;
        for (int attempt = 1; attempt <= MAX_UPLOAD_ATTEMPTS; attempt++) {
            try {
                return driveClient.uploadFile(accessToken, conn.getFolderId(), targetName, contentType, content);
            } catch (DriveAuthorizationExpiredException ex) {
                stateWriter.markExpired(roomId, ex.getMessage());
                throw new ConflictException("Google Drive authorization expired; a classroom CR must reconnect Google Drive.");
            } catch (DriveTransientException ex) {
                lastTransient = ex;
            }
        }
        String errMsg = lastTransient != null ? lastTransient.getMessage() : "Google Drive upload failed";
        stateWriter.recordError(roomId, errMsg);
        throw new ServiceUnavailableException("Google Drive upload failed after retries; please retry.");
    }

    public Resource loadFromClassroom(ClassroomDriveConnection conn, String providerFileId) {
        Long roomId = conn.getClassroom().getId();
        String accessToken = refreshAccessTokenOrMarkExpired(conn);
        try {
            byte[] bytes = driveClient.downloadFile(accessToken, providerFileId);
            return new ByteArrayResource(bytes);
        } catch (DriveAuthorizationExpiredException ex) {
            stateWriter.markExpired(roomId, ex.getMessage());
            throw new ConflictException("Google Drive authorization expired; a classroom CR must reconnect Google Drive.");
        } catch (DriveTransientException ex) {
            stateWriter.recordError(roomId, ex.getMessage());
            throw new ServiceUnavailableException("Google Drive download temporarily unavailable; please retry.");
        }
    }

    public void deleteFromClassroom(ClassroomDriveConnection conn, String providerFileId) {
        if (conn == null || conn.getStatus() != DriveConnectionStatus.CONNECTED
                || conn.getEncryptedRefreshToken() == null || providerFileId == null) {
            return;
        }
        try {
            String accessToken = refreshAccessTokenOrMarkExpired(conn);
            driveClient.deleteFile(accessToken, providerFileId);
        } catch (RuntimeException ignored) {
            // Detaching/removing unattached metadata succeeds even if remote cleanup fails.
        }
    }

    @Override
    public String store(MultipartFile file, String storedName) {
        throw new UnsupportedOperationException("Use storeInClassroom for classroom Google Drive uploads");
    }

    @Override
    public Resource loadAsResource(String storedName) {
        Attachment att = attachmentRepository.findByStoredName(storedName)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", storedName));
        if (att.getClassroom() == null || att.getProviderFileId() == null) {
            throw new ResourceNotFoundException("Attachment", storedName);
        }
        ClassroomDriveConnection conn = connectionRepository.findByClassroomId(att.getClassroom().getId())
                .orElseThrow(() -> new ConflictException("Google Drive connection not found for classroom"));
        return loadFromClassroom(conn, att.getProviderFileId());
    }

    @Override
    public void delete(String storedName) {
        attachmentRepository.findByStoredName(storedName).ifPresent(att -> {
            if (att.getClassroom() != null && att.getProviderFileId() != null) {
                connectionRepository.findByClassroomId(att.getClassroom().getId())
                        .ifPresent(conn -> deleteFromClassroom(conn, att.getProviderFileId()));
            }
        });
    }

    @Override
    public StorageType storageType() {
        return StorageType.GOOGLE_DRIVE;
    }

    private String refreshAccessTokenOrMarkExpired(ClassroomDriveConnection conn) {
        if (conn.getEncryptedRefreshToken() == null || conn.getEncryptedRefreshToken().isBlank()) {
            stateWriter.markExpired(conn.getClassroom().getId(), "Missing refresh credential");
            throw new ConflictException("Google Drive authorization is missing; a classroom CR must reconnect.");
        }
        try {
            String refreshToken = encryptor.decrypt(conn.getEncryptedRefreshToken());
            return driveClient.refreshAccessToken(refreshToken);
        } catch (DriveAuthorizationExpiredException ex) {
            stateWriter.markExpired(conn.getClassroom().getId(), ex.getMessage());
            throw new ConflictException("Google Drive authorization expired; a classroom CR must reconnect Google Drive.");
        } catch (DriveTransientException ex) {
            stateWriter.recordError(conn.getClassroom().getId(), ex.getMessage());
            throw new ServiceUnavailableException("Google Drive authorization check failed temporarily; please retry.");
        }
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read uploaded file bytes", ex);
        }
    }
}
