package edu.kuet.classsync.upload.controller;

import edu.kuet.classsync.upload.dto.FileDownload;
import edu.kuet.classsync.upload.dto.FileUploadResponse;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.upload.service.UploadFacade;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private final UploadFacade uploadFacade;

    public FileController(UploadFacade uploadFacade) {
        this.uploadFacade = uploadFacade;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('TEACHER','CR')")
    public ResponseEntity<FileUploadResponse> upload(@RequestParam("file") MultipartFile file) {
        FileUploadResponse uploaded = uploadFacade.upload(file);
        return ResponseEntity.created(URI.create(uploaded.url())).body(uploaded);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        FileDownload download = uploadFacade.load(id);
        Attachment attachment = download.attachment();
        MediaType mediaType = parseMediaType(attachment.getContentType());
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(attachment.getOriginalName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(download.resource());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('TEACHER','CR','ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        uploadFacade.delete(id);
        return ResponseEntity.noContent().build();
    }

    private static MediaType parseMediaType(String contentType) {
        try {
            return MediaType.parseMediaType(contentType);
        } catch (IllegalArgumentException ex) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
