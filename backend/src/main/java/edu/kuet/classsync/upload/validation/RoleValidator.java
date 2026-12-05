package edu.kuet.classsync.upload.validation;

import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import org.springframework.web.multipart.MultipartFile;

/** Prevents students from uploading attachments. */
public class RoleValidator extends UploadValidator {

    @Override
    protected void check(MultipartFile file, User uploader) {
        if (uploader == null || !(uploader.hasRole(RoleName.TEACHER)
                || uploader.hasRole(RoleName.CR)
                || uploader.hasRole(RoleName.ADMIN))) {
            throw new ForbiddenOperationException("Only teachers or CR can upload files");
        }
    }
}
