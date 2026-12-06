package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.assignment.dto.SubmissionResponse;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.form.dto.FormSubmissionResponse;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.ClassroomAttachmentResponse;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.DetachAttachmentResponse;
import edu.kuet.classsync.upload.dto.FileDownload;
import edu.kuet.classsync.upload.dto.FileUploadResponse;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.upload.service.UploadFacade;
import edu.kuet.classsync.user.entity.RoleName;
import jakarta.validation.Valid;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Classroom-scoped REST API for E12: shared classroom feed, personal "My teaching" workspace,
 * multi-tagged assignments/forms, room attachments, and typed post references.
 */
@RestController
@RequestMapping("/api/v1/classrooms/{roomId}")
public class ClassroomCourseworkController {

    private final ClassroomCourseworkService courseworkService;
    private final PostReferenceService referenceService;
    private final UploadFacade uploadFacade;
    private final ClassroomService classrooms;

    public ClassroomCourseworkController(
            ClassroomCourseworkService courseworkService,
            PostReferenceService referenceService,
            UploadFacade uploadFacade,
            ClassroomService classrooms) {
        this.courseworkService = courseworkService;
        this.referenceService = referenceService;
        this.uploadFacade = uploadFacade;
        this.classrooms = classrooms;
    }

    // ---- Shared Classroom Feed & My Teaching ----

    @GetMapping("/feed")
    public List<ClassroomFeedItem> feed(
            @PathVariable Long roomId,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Boolean noSubject,
            @RequestParam(required = false) FeedItemType type,
            @RequestParam(defaultValue = "") String q) {
        return courseworkService.getFeed(roomId, sectionId, subjectId, noSubject, type, q);
    }

    @GetMapping("/teaching")
    public MyTeachingResponse myTeaching(@PathVariable Long roomId) {
        return courseworkService.getMyTeaching(roomId);
    }

    // ---- Room Assignments ----

    @GetMapping("/assignments")
    public List<ClassroomAssignmentResponse> listAssignments(
            @PathVariable Long roomId,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Boolean noSubject,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sort) {
        return courseworkService.listAssignments(roomId, sectionId, subjectId, noSubject, status, sort);
    }

    @GetMapping("/assignments/{id}")
    public ClassroomAssignmentResponse getAssignment(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.getAssignment(roomId, id);
    }

    @PostMapping("/assignments")
    public ResponseEntity<ClassroomAssignmentResponse> createAssignment(
            @PathVariable Long roomId,
            @Valid @RequestBody ClassroomAssignmentRequest request) {
        ClassroomAssignmentResponse created = courseworkService.createAssignment(roomId, request);
        return ResponseEntity.created(URI.create("/api/v1/classrooms/" + roomId + "/assignments/" + created.id()))
                .body(created);
    }

    @PutMapping("/assignments/{id}")
    public ClassroomAssignmentResponse updateAssignment(
            @PathVariable Long roomId,
            @PathVariable Long id,
            @Valid @RequestBody ClassroomAssignmentRequest request) {
        return courseworkService.updateAssignment(roomId, id, request);
    }

    @PostMapping("/assignments/{id}/publish")
    public ClassroomAssignmentResponse publishAssignment(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.publishAssignment(roomId, id);
    }

    @PostMapping("/assignments/{id}/close")
    public ClassroomAssignmentResponse closeAssignment(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.closeAssignment(roomId, id);
    }

    @PostMapping("/assignments/{id}/archive")
    public ClassroomAssignmentResponse archiveAssignment(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.archiveAssignment(roomId, id);
    }

    @PostMapping("/assignments/{id}/attachment/detach")
    public DetachAttachmentResponse detachAssignmentAttachment(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.detachAssignmentAttachment(roomId, id);
    }

    @PostMapping("/assignments/{id}/attachment/reattach/{attachmentId}")
    public ClassroomAssignmentResponse reattachAssignmentAttachment(
            @PathVariable Long roomId,
            @PathVariable Long id,
            @PathVariable Long attachmentId) {
        return courseworkService.reattachAssignmentAttachment(roomId, id, attachmentId);
    }

    @DeleteMapping("/assignments/{id}")
    public ResponseEntity<Void> deleteAssignment(@PathVariable Long roomId, @PathVariable Long id) {
        courseworkService.deleteAssignment(roomId, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/assignments/{id}/complete")
    public ResponseEntity<SubmissionResponse> completeAssignment(@PathVariable Long roomId, @PathVariable Long id) {
        SubmissionResponse created = courseworkService.completeAssignment(roomId, id);
        return ResponseEntity.created(URI.create("/api/v1/classrooms/" + roomId + "/assignments/" + id + "/submissions"))
                .body(created);
    }

    @DeleteMapping("/assignments/{id}/complete")
    public ResponseEntity<Void> uncompleteAssignment(@PathVariable Long roomId, @PathVariable Long id) {
        courseworkService.uncompleteAssignment(roomId, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/assignments/{id}/submissions")
    public List<SubmissionResponse> listSubmissions(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.listAssignmentSubmissions(roomId, id);
    }

    // ---- Room Forms ----

    @GetMapping("/forms")
    public List<ClassroomFormResponse> listForms(
            @PathVariable Long roomId,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Boolean noSubject,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sort) {
        return courseworkService.listForms(roomId, sectionId, subjectId, noSubject, status, sort);
    }

    @GetMapping("/forms/{id}")
    public ClassroomFormResponse getForm(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.getForm(roomId, id);
    }

    @PostMapping("/forms")
    public ResponseEntity<ClassroomFormResponse> createForm(
            @PathVariable Long roomId,
            @Valid @RequestBody ClassroomFormRequest request) {
        ClassroomFormResponse created = courseworkService.createForm(roomId, request);
        return ResponseEntity.created(URI.create("/api/v1/classrooms/" + roomId + "/forms/" + created.id()))
                .body(created);
    }

    @PutMapping("/forms/{id}")
    public ClassroomFormResponse updateForm(
            @PathVariable Long roomId,
            @PathVariable Long id,
            @Valid @RequestBody ClassroomFormRequest request) {
        return courseworkService.updateForm(roomId, id, request);
    }

    @PostMapping("/forms/{id}/archive")
    public ClassroomFormResponse archiveForm(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.archiveForm(roomId, id);
    }

    @DeleteMapping("/forms/{id}")
    public ResponseEntity<Void> deleteForm(@PathVariable Long roomId, @PathVariable Long id) {
        courseworkService.deleteForm(roomId, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forms/{id}/submit")
    public ResponseEntity<FormSubmissionResponse> submitForm(@PathVariable Long roomId, @PathVariable Long id) {
        FormSubmissionResponse created = courseworkService.submitForm(roomId, id);
        return ResponseEntity.created(URI.create("/api/v1/classrooms/" + roomId + "/forms/" + id + "/responses"))
                .body(created);
    }

    @DeleteMapping("/forms/{id}/submit")
    public ResponseEntity<Void> unsubmitForm(@PathVariable Long roomId, @PathVariable Long id) {
        courseworkService.unsubmitForm(roomId, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/forms/{id}/responses")
    public List<FormSubmissionResponse> listFormResponses(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.listFormResponses(roomId, id);
    }

    // ---- Room Files ----

    @GetMapping("/files")
    public List<ClassroomAttachmentResponse> listFiles(@PathVariable Long roomId) {
        return uploadFacade.listForClassroom(roomId);
    }

    @PostMapping(value = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FileUploadResponse> uploadFile(
            @PathVariable Long roomId,
            @RequestParam("file") MultipartFile file,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        if (actor.getRole() != RoleName.CR && actor.getRole() != RoleName.TEACHER) {
            throw new ForbiddenOperationException("Only classroom teachers or CRs can upload files");
        }
        FileUploadResponse uploaded = uploadFacade.uploadForClassroom(
                file, actor.getRoom(), actor.getUser(), idempotencyKey);
        return ResponseEntity.created(URI.create(uploaded.url())).body(uploaded);
    }

    @GetMapping("/files/{fileId}")
    public ResponseEntity<Resource> downloadFile(@PathVariable Long roomId, @PathVariable Long fileId) {
        classrooms.requireMember(roomId);
        FileDownload download = uploadFacade.loadForClassroom(roomId, fileId);
        Attachment attachment = download.attachment();
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(attachment.getContentType());
        } catch (IllegalArgumentException ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(attachment.getOriginalName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(download.resource());
    }

    @DeleteMapping("/files/{fileId}")
    public ResponseEntity<Void> deleteFile(@PathVariable Long roomId, @PathVariable Long fileId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        uploadFacade.deleteForClassroom(roomId, fileId, actor.getUser());
        return ResponseEntity.noContent().build();
    }

    // ---- Typed Post References ----

    @PostMapping("/references")
    public ResponseEntity<ResolvedReferenceResponse> createReference(
            @PathVariable Long roomId,
            @Valid @RequestBody PostReferenceRequest request) {
        ResolvedReferenceResponse created = referenceService.create(roomId, request);
        return ResponseEntity.created(URI.create("/api/v1/classrooms/" + roomId + "/references/" + created.id()))
                .body(created);
    }

    @DeleteMapping("/references/{refId}")
    public ResponseEntity<Void> deleteReference(@PathVariable Long roomId, @PathVariable Long refId) {
        referenceService.delete(roomId, refId);
        return ResponseEntity.noContent().build();
    }
}
