package edu.kuet.classsync.upload.validation;

import edu.kuet.classsync.user.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Assembles and runs the upload validation chain: notEmpty -> size -> type -> role. */
@Component
public class UploadValidationChain {

    private final UploadValidator head;

    public UploadValidationChain(@Value("${app.upload.max-size-mb:10}") long maxSizeMb) {
        UploadValidator notEmpty = new FileNotEmptyValidator();
        notEmpty.setNext(new FileSizeValidator(maxSizeMb))
                .setNext(new ContentTypeValidator())
                .setNext(new RoleValidator());
        this.head = notEmpty;
    }

    public void validate(MultipartFile file, User uploader) {
        head.validate(file, uploader);
    }
}
