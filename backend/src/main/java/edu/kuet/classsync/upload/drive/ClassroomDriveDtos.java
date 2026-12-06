package edu.kuet.classsync.upload.drive;

import edu.kuet.classsync.upload.entity.StorageType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** DTOs for E15 per-classroom Google Drive OAuth, folder management, file inventory, and detach/undo. */
public final class ClassroomDriveDtos {

    private ClassroomDriveDtos() { }

    public record AuthorizeRequest(DriveOAuthMode mode) { }

    public record AuthorizeResponse(
            String authorizationUrl,
            String state,
            DriveOAuthMode mode,
            String scope,
            Instant expiresAt) { }

    public record CallbackRequest(
            @NotBlank(message = "Authorization code is required") String code,
            @NotBlank(message = "OAuth state is required") String state) { }

    public record CreateFolderRequest(
            @NotBlank(message = "Folder name is required")
            @Size(max = 120, message = "Folder name must be at most 120 characters")
            String name) { }

    public record SelectFolderRequest(
            @NotBlank(message = "Folder ID is required") String folderId) { }

    public record DriveStorageStatusResponse(
            Long classroomId,
            boolean oauthConfigured,
            String redirectUri,
            DriveConnectionStatus status,
            Long ownerUserId,
            String ownerName,
            String connectedAccountEmail,
            String folderId,
            String folderName,
            String grantedScope,
            String lastError,
            Instant connectedAt,
            String sharingBoundaryNotice) { }

    public record ClassroomAttachmentResponse(
            Long id,
            String name,
            String contentType,
            long size,
            StorageType storageType,
            String providerFileId,
            String providerFolderId,
            String parentItemType,
            Long parentItemId,
            Long uploadedById,
            String uploadedByName,
            String downloadUrl,
            String externalSharingNote,
            Instant createdAt) { }

    public record DetachAttachmentResponse(
            Long assignmentId,
            Long attachmentId,
            StorageType storageType,
            String providerFileId,
            String providerFolderId,
            boolean driveFileDeleted,
            String explanation) { }
}
