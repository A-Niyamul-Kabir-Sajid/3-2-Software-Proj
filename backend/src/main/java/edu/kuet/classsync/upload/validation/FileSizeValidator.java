package edu.kuet.classsync.upload.validation;

import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.user.entity.User;
import org.springframework.web.multipart.MultipartFile;

/** Enforces the configured maximum upload size in megabytes. */
public class FileSizeValidator extends UploadValidator {

    private final long maxSizeMb;
    private final long maxBytes;

    public FileSizeValidator(long maxSizeMb) {
        this.maxSizeMb = maxSizeMb;
        this.maxBytes = maxSizeMb * 1024L * 1024L;
    }

    @Override
    protected void check(MultipartFile file, User uploader) {
        if (file.getSize() > maxBytes) {
            throw new BadRequestException("File exceeds maximum allowed size of " + maxSizeMb + " MB");
        }
    }
}
