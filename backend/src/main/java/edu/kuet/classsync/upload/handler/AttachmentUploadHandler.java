package edu.kuet.classsync.upload.handler;

import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.upload.storage.FileStorage;
import edu.kuet.classsync.upload.storage.StorageFactory;
import edu.kuet.classsync.upload.validation.UploadValidationChain;
import edu.kuet.classsync.user.entity.User;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Concrete upload handler persisting attachments via {@link StorageFactory}. */
@Component
public class AttachmentUploadHandler extends AbstractUploadHandler {

    private static final Logger log = LoggerFactory.getLogger(AttachmentUploadHandler.class);

    private final UploadValidationChain validationChain;
    private final FileStorage storage;
    private final AttachmentRepository attachmentRepository;

    public AttachmentUploadHandler(UploadValidationChain validationChain,
                                   StorageFactory storageFactory,
                                   AttachmentRepository attachmentRepository) {
        this.validationChain = validationChain;
        this.storage = storageFactory.createStorage();
        this.attachmentRepository = attachmentRepository;
    }

    public Attachment handleForClassroom(MultipartFile file, Classroom classroom, User uploader) {
        validationChain.validateFileOnly(file);
        String storedName = store(file);
        String original = cleanOriginalName(file.getOriginalFilename());
        String contentType = resolveContentType(file);
        Attachment saved = attachmentRepository.save(new Attachment(
                classroom,
                original,
                storedName,
                contentType,
                file.getSize(),
                storage.storageType(),
                uploader));
        afterUpload(saved);
        return saved;
    }

    public void validateFileOnly(MultipartFile file) {
        validationChain.validateFileOnly(file);
    }

    public String generateStoredName(MultipartFile file) {
        String original = cleanOriginalName(file.getOriginalFilename());
        String ext = extractExtension(original);
        return UUID.randomUUID() + (ext.isEmpty() ? "" : "." + ext);
    }

    public String resolveCleanOriginalName(MultipartFile file) {
        return cleanOriginalName(file.getOriginalFilename());
    }

    public String resolveContentType(MultipartFile file) {
        return file.getContentType() != null && !file.getContentType().isBlank()
                ? file.getContentType()
                : "application/octet-stream";
    }

    @Override
    protected void validate(MultipartFile file, User uploader) {
        validationChain.validate(file, uploader);
    }

    @Override
    protected String store(MultipartFile file) {
        String original = cleanOriginalName(file.getOriginalFilename());
        String ext = extractExtension(original);
        String storedName = UUID.randomUUID() + (ext.isEmpty() ? "" : "." + ext);
        return storage.store(file, storedName);
    }

    @Override
    protected Attachment persist(MultipartFile file, String storedName, User uploader) {
        String original = cleanOriginalName(file.getOriginalFilename());
        String contentType = file.getContentType() != null && !file.getContentType().isBlank()
                ? file.getContentType()
                : "application/octet-stream";
        return attachmentRepository.save(new Attachment(
                original,
                storedName,
                contentType,
                file.getSize(),
                storage.storageType(),
                uploader));
    }

    @Override
    protected void afterUpload(Attachment attachment) {
        log.info("Stored attachment {} ({}, {} bytes)", attachment.getId(), attachment.getOriginalName(), attachment.getSizeBytes());
    }

    private static String cleanOriginalName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "file";
        }
        return Path.of(raw).getFileName().toString();
    }

    private static String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
