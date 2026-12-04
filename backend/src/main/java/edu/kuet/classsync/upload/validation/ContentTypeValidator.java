package edu.kuet.classsync.upload.validation;

import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.user.entity.User;
import java.util.Locale;
import java.util.Set;
import org.springframework.web.multipart.MultipartFile;

/** Restricts uploads to safe document, image, and archive formats (pdf, docx, pptx, png, jpg, zip). */
public class ContentTypeValidator extends UploadValidator {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "docx", "pptx", "png", "jpg", "jpeg", "zip");

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "image/png",
            "image/jpeg",
            "image/jpg",
            "application/zip",
            "application/x-zip-compressed");

    @Override
    protected void check(MultipartFile file, User uploader) {
        String filename = file.getOriginalFilename();
        String ext = extractExtension(filename);
        String contentType = file.getContentType();

        boolean extAllowed = ALLOWED_EXTENSIONS.contains(ext);
        boolean typeAllowed = contentType == null
                || contentType.isBlank()
                || "application/octet-stream".equalsIgnoreCase(contentType)
                || ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT));

        if (!extAllowed || !typeAllowed) {
            throw new BadRequestException("Unsupported file type. Allowed: pdf, docx, pptx, png, jpg, zip");
        }
    }

    private static String extractExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
