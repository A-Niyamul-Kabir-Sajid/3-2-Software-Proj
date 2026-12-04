package edu.kuet.classsync.upload.validation;

import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.user.entity.User;
import org.springframework.web.multipart.MultipartFile;

/** Rejects missing or zero-byte uploads. */
public class FileNotEmptyValidator extends UploadValidator {

    @Override
    protected void check(MultipartFile file, User uploader) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file must not be empty");
        }
    }
}
