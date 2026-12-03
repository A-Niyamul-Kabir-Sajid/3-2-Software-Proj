package edu.kuet.classsync.upload.handler;

import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.user.entity.User;
import org.springframework.web.multipart.MultipartFile;

/** Template Method defining the upload pipeline: validate -> store -> persist -> afterUpload. */
public abstract class AbstractUploadHandler {

    public final Attachment handle(MultipartFile file, User uploader) {
        validate(file, uploader);
        String storedName = store(file);
        Attachment saved = persist(file, storedName, uploader);
        afterUpload(saved);
        return saved;
    }

    protected abstract void validate(MultipartFile file, User uploader);

    protected abstract String store(MultipartFile file);

    protected abstract Attachment persist(MultipartFile file, String storedName, User uploader);

    protected void afterUpload(Attachment attachment) {
        // Optional post-upload hook.
    }
}
