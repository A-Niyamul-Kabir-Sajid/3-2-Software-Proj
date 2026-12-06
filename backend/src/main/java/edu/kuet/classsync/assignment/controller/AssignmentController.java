package edu.kuet.classsync.assignment.controller;

import edu.kuet.classsync.assignment.dto.AssignmentRequest;
import edu.kuet.classsync.assignment.dto.AssignmentResponse;
import edu.kuet.classsync.assignment.dto.SubmissionResponse;
import edu.kuet.classsync.assignment.service.AssignmentService;
import edu.kuet.classsync.common.dto.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assignments")
public class AssignmentController {

    private final AssignmentService service;

    public AssignmentController(AssignmentService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<AssignmentResponse> list(
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sort,
            @PageableDefault(size = 20) Pageable pageable) {
        return service.list(subjectId, status, sort, pageable);
    }

    @GetMapping("/{id}")
    public AssignmentResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('TEACHER','CR')")
    public ResponseEntity<AssignmentResponse> create(@Valid @RequestBody AssignmentRequest request) {
        AssignmentResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/assignments/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('TEACHER','CR','ADMIN')")
    public AssignmentResponse update(@PathVariable Long id, @Valid @RequestBody AssignmentRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('TEACHER','CR')")
    public AssignmentResponse publish(@PathVariable Long id) {
        return service.publish(id);
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('TEACHER','CR')")
    public AssignmentResponse close(@PathVariable Long id) {
        return service.close(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('TEACHER','CR','ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('STUDENT','CR')")
    public ResponseEntity<SubmissionResponse> complete(@PathVariable Long id) {
        SubmissionResponse created = service.complete(id);
        return ResponseEntity.created(URI.create("/api/v1/assignments/" + id + "/submissions")).body(created);
    }

    @DeleteMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('STUDENT','CR')")
    public ResponseEntity<Void> uncomplete(@PathVariable Long id) {
        service.uncomplete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/submissions")
    @PreAuthorize("hasAnyRole('TEACHER','CR')")
    public List<SubmissionResponse> listSubmissions(@PathVariable Long id) {
        return service.listSubmissions(id);
    }
}
