package edu.kuet.classsync.upload.service;

import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.common.pattern.PostDraft;
import edu.kuet.classsync.common.pattern.PostFactory;
import edu.kuet.classsync.common.pattern.PostType;
import edu.kuet.classsync.upload.dto.FileDownload;
import edu.kuet.classsync.upload.dto.FileUploadResponse;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.upload.handler.AttachmentUploadHandler;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.upload.storage.FileStorage;
import edu.kuet.classsync.upload.storage.StorageFactory;
import edu.kuet.classsync.upload.storage.UrlResolver;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.Objects;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Facade hiding validation chain, storage factory, upload handler, and post factory from controllers. */
@Service
public class UploadFacade {

    private final AttachmentUploadHandler uploadHandler;
    private final FileStorage fileStorage;
    private final UrlResolver urlResolver;
    private final AttachmentRepository attachmentRepository;
    private final AssignmentRepository assignmentRepository;
    private final CurrentUserProvider currentUser;
    private final PostFactory postFactory;

    public UploadFacade(AttachmentUploadHandler uploadHandler,
                        StorageFactory storageFactory,
                        AttachmentRepository attachmentRepository,
                        AssignmentRepository assignmentRepository,
                        CurrentUserProvider currentUser,
                        PostFactory postFactory) {
        this.uploadHandler = uploadHandler;
        this.fileStorage = storageFactory.createStorage();
        this.urlResolver = storageFactory.createUrlResolver();
        this.attachmentRepository = attachmentRepository;
        this.assignmentRepository = assignmentRepository;
        this.currentUser = currentUser;
        this.postFactory = postFactory;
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
        Attachment saved = uploadHandler.handleForClassroom(file, classroom, uploader);
        return new FileUploadResponse(
                saved.getId(),
                saved.getOriginalName(),
                "/api/v1/classrooms/" + classroom.getId() + "/files/" + saved.getId(),
                saved.getSizeBytes());
    }

    @Transactional(readOnly = true)
    public FileDownload loadForClassroom(Long roomId, Long fileId) {
        Attachment attachment = attachmentRepository.findByIdAndClassroomId(fileId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", fileId));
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
        String storedName = attachment.getStoredName();
        attachmentRepository.delete(attachment);
        fileStorage.delete(storedName);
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
