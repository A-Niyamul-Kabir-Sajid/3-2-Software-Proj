package edu.kuet.classsync.upload.service;

import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.common.pattern.PostDraft;
import edu.kuet.classsync.common.pattern.PostFactory;
import edu.kuet.classsync.common.pattern.PostType;
import edu.kuet.classsync.upload.drive.ClassroomDriveConnection;
import edu.kuet.classsync.upload.drive.ClassroomDriveConnectionRepository;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.ClassroomAttachmentResponse;
import edu.kuet.classsync.upload.drive.ClassroomDriveService;
import edu.kuet.classsync.upload.drive.DriveConnectionStatus;
import edu.kuet.classsync.upload.drive.GoogleDriveClient.DriveUploadedFile;
import edu.kuet.classsync.upload.drive.GoogleDriveFileStorage;
import edu.kuet.classsync.upload.dto.FileDownload;
import edu.kuet.classsync.upload.dto.FileUploadResponse;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.upload.entity.StorageType;
import edu.kuet.classsync.upload.handler.AttachmentUploadHandler;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.upload.storage.FileStorage;
import edu.kuet.classsync.upload.storage.StorageFactory;
import edu.kuet.classsync.upload.storage.UrlResolver;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import java.util.Objects;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Facade hiding validation chain, storage factory, Drive storage adapter, upload handler, and post factory. */
@Service
public class UploadFacade {

    private final AttachmentUploadHandler uploadHandler;
    private final FileStorage fileStorage;
    private final UrlResolver urlResolver;
    private final AttachmentRepository attachmentRepository;
    private final AssignmentRepository assignmentRepository;
    private final CurrentUserProvider currentUser;
    private final PostFactory postFactory;
    private final ClassroomDriveConnectionRepository driveConnectionRepository;
    private final ClassroomDriveService driveService;
    private final GoogleDriveFileStorage driveFileStorage;
    private final ClassroomService classrooms;

    public UploadFacade(AttachmentUploadHandler uploadHandler,
                        StorageFactory storageFactory,
                        AttachmentRepository attachmentRepository,
                        AssignmentRepository assignmentRepository,
                        CurrentUserProvider currentUser,
                        PostFactory postFactory,
                        ClassroomDriveConnectionRepository driveConnectionRepository,
                        ClassroomDriveService driveService,
                        GoogleDriveFileStorage driveFileStorage,
                        ClassroomService classrooms) {
        this.uploadHandler = uploadHandler;
        this.fileStorage = storageFactory.createStorage();
        this.urlResolver = storageFactory.createUrlResolver();
        this.attachmentRepository = attachmentRepository;
        this.assignmentRepository = assignmentRepository;
        this.currentUser = currentUser;
        this.postFactory = postFactory;
        this.driveConnectionRepository = driveConnectionRepository;
        this.driveService = driveService;
        this.driveFileStorage = driveFileStorage;
        this.classrooms = classrooms;
    }

    @Transactional
    public FileUploadResponse upload(MultipartFile file) {
        User uploader = currentUser.get();
        Attachment saved = uploadHandler.handle(file, uploader);
        return new FileUploadResponse(
                saved.getId(),
                saved.getOriginalName(),
                urlResolver.resolve(saved.getId()),
                saved.getSizeBytes());
    }

    @Transactional
    public BaseEntity uploadAndBuildPost(MultipartFile file, PostType type, PostDraft draft) {
        User actor = currentUser.get();
        Attachment attachment = file == null ? draft.attachment() : uploadHandler.handle(file, actor);
        PostDraft enriched = new PostDraft(
                draft.title(),
                draft.body(),
                draft.pinned(),
                draft.subject(),
                draft.dueAt(),
                draft.link(),
                attachment);
        return postFactory.create(type, enriched, actor);
    }

    @Transactional
    public FileUploadResponse uploadForClassroom(MultipartFile file, Classroom classroom, User uploader) {
        return uploadForClassroom(file, classroom, uploader, null);
    }

    @Transactional
    public FileUploadResponse uploadForClassroom(
            MultipartFile file, Classroom classroom, User uploader, String idempotencyKey) {
        String normalizedKey = idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey.trim();
        if (normalizedKey != null) {
            var existing = attachmentRepository.findByClassroomIdAndIdempotencyKey(classroom.getId(), normalizedKey);
            if (existing.isPresent()) {
                Attachment att = existing.get();
                return new FileUploadResponse(
                        att.getId(),
                        att.getOriginalName(),
                        classroomDownloadUrl(classroom.getId(), att.getId()),
                        att.getSizeBytes());
            }
        }

        uploadHandler.validateFileOnly(file);
        ClassroomDriveConnection conn = driveConnectionRepository.findByClassroomId(classroom.getId()).orElse(null);
        DriveConnectionStatus effective = driveService.effectiveStatus(classroom.getId(), conn);

        Attachment saved;
        if (conn == null || effective == DriveConnectionStatus.DISCONNECTED) {
            saved = uploadHandler.handleForClassroom(file, classroom, uploader);
            if (normalizedKey != null) {
                saved.setIdempotencyKey(normalizedKey);
                saved = attachmentRepository.saveAndFlush(saved);
            }
        } else if (effective == DriveConnectionStatus.EXPIRED || effective == DriveConnectionStatus.HANDOVER_REQUIRED) {
            throw new ConflictException(
                    "Google Drive connection status is " + effective + "; a CR must reconnect or complete handover.");
        } else {
            if (conn.getFolderId() == null || conn.getFolderId().isBlank()) {
                throw new BadRequestException("Select or create a Google Drive folder in Settings -> Storage before uploading.");
            }
            String storedName = uploadHandler.generateStoredName(file);
            DriveUploadedFile uploaded = driveFileStorage.storeInClassroom(conn, file, storedName);
            Attachment driveAtt = new Attachment(
                    classroom,
                    uploadHandler.resolveCleanOriginalName(file),
                    storedName,
                    uploadHandler.resolveContentType(file),
                    file.getSize(),
                    StorageType.GOOGLE_DRIVE,
                    uploader);
            driveAtt.bindDriveMetadata(
                    uploaded.fileId(),
                    uploaded.folderId(),
                    ClassroomDriveService.SHARING_BOUNDARY_NOTICE);
            driveAtt.setIdempotencyKey(normalizedKey);
            saved = attachmentRepository.saveAndFlush(driveAtt);
        }

        return new FileUploadResponse(
                saved.getId(),
                saved.getOriginalName(),
                classroomDownloadUrl(classroom.getId(), saved.getId()),
                saved.getSizeBytes());
    }

    @Transactional(readOnly = true)
    public List<ClassroomAttachmentResponse> listForClassroom(Long roomId) {
        classrooms.requireMember(roomId);
        return attachmentRepository.findByClassroomIdOrderByCreatedAtDescIdDesc(roomId).stream()
                .map(att -> new ClassroomAttachmentResponse(
                        att.getId(),
                        att.getOriginalName(),
                        att.getContentType(),
                        att.getSizeBytes(),
                        att.getStorageType(),
                        att.getProviderFileId(),
                        att.getProviderFolderId(),
                        att.getParentItemType(),
                        att.getParentItemId(),
                        att.getUploadedBy().getId(),
                        att.getUploadedBy().getName(),
                        classroomDownloadUrl(roomId, att.getId()),
                        att.getExternalSharingNote(),
                        att.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public FileDownload loadForClassroom(Long roomId, Long fileId) {
        Attachment attachment = attachmentRepository.findByIdAndClassroomId(fileId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", fileId));
        if (attachment.getStorageType() == StorageType.GOOGLE_DRIVE) {
            ClassroomDriveConnection conn = driveConnectionRepository.findByClassroomId(roomId)
                    .orElseThrow(() -> new ConflictException(
                            "Google Drive is not connected for this classroom; a CR must reconnect to restore downloads."));
            if (conn.getStatus() != DriveConnectionStatus.CONNECTED) {
                throw new ConflictException(
                        "Google Drive connection is " + conn.getStatus() + "; a CR must reconnect to restore downloads.");
            }
            Resource resource = driveFileStorage.loadFromClassroom(conn, attachment.getProviderFileId());
            return new FileDownload(attachment, resource);
        }
        Resource resource = fileStorage.loadAsResource(attachment.getStoredName());
        return new FileDownload(attachment, resource);
    }

    @Transactional
    public void deleteForClassroom(Long roomId, Long fileId, User actor) {
        Attachment attachment = attachmentRepository.findByIdAndClassroomId(fileId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", fileId));
        if (!Objects.equals(attachment.getUploadedBy().getId(), actor.getId())) {
            throw new ForbiddenOperationException("Only the uploader can delete this classroom file");
        }
        if (assignmentRepository.existsByAttachmentId(fileId)) {
            throw new ConflictException("File " + fileId + " is attached to an assignment");
        }
        if (attachment.getStorageType() == StorageType.GOOGLE_DRIVE) {
            ClassroomDriveConnection conn = driveConnectionRepository.findByClassroomId(roomId).orElse(null);
            String providerFileId = attachment.getProviderFileId();
            attachmentRepository.delete(attachment);
            driveFileStorage.deleteFromClassroom(conn, providerFileId);
            return;
        }
        String storedName = attachment.getStoredName();
        attachmentRepository.delete(attachment);
        fileStorage.delete(storedName);
    }

    private static String classroomDownloadUrl(Long roomId, Long fileId) {
        return "/api/v1/classrooms/" + roomId + "/files/" + fileId;
    }

    @Transactional(readOnly = true)
    public FileDownload load(Long id) {
        Attachment attachment = findAttachment(id);
        if (attachment.getClassroom() != null) {
            throw new ResourceNotFoundException("Attachment", id);
        }
        Resource resource = fileStorage.loadAsResource(attachment.getStoredName());
        return new FileDownload(attachment, resource);
    }

    @Transactional
    public void delete(Long id) {
        User actor = currentUser.get();
        Attachment attachment = findAttachment(id);
        boolean isAdmin = actor.hasRole(RoleName.ADMIN);
        boolean isUploader = Objects.equals(attachment.getUploadedBy().getId(), actor.getId());
        if (!isAdmin && !isUploader) {
            throw new ForbiddenOperationException("Only the uploader or an ADMIN can delete this file");
        }
        if (assignmentRepository.existsByAttachmentId(id)) {
            throw new ConflictException("File " + id + " is attached to an assignment");
        }
        String storedName = attachment.getStoredName();
        attachmentRepository.delete(attachment);
        fileStorage.delete(storedName);
    }

    private Attachment findAttachment(Long id) {
        return attachmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", id));
    }
}
