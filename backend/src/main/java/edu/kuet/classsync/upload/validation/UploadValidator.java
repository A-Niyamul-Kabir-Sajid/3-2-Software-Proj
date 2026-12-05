package edu.kuet.classsync.upload.validation;

import edu.kuet.classsync.user.entity.User;
import org.springframework.web.multipart.MultipartFile;

/** Chain of Responsibility base node for validating an uploaded file and its uploader. */
public abstract class UploadValidator {

    private UploadValidator next;

    public UploadValidator setNext(UploadValidator next) {
        this.next = next;
        return next;
    }

    public final void validate(MultipartFile file, User uploader) {
        check(file, uploader);
        if (next != null) {
            next.validate(file, uploader);
        }
    }

    protected abstract void check(MultipartFile file, User uploader);
}
