package edu.kuet.classsync.form.controller;

import edu.kuet.classsync.common.dto.PageResponse;
import edu.kuet.classsync.form.dto.ClassFormResponse;
import edu.kuet.classsync.form.dto.FormRequest;
import edu.kuet.classsync.form.dto.FormSubmissionResponse;
import edu.kuet.classsync.form.service.FormService;
import jakarta.validation.Valid;
import java.net.URI;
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
@RequestMapping("/api/v1/forms")
public class FormController {

    private final FormService service;

    public FormController(FormService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<ClassFormResponse> list(
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20) Pageable pageable) {
        return service.list(status, pageable);
    }

    @GetMapping("/{id}")
    public ClassFormResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CR','TEACHER')")
    public ResponseEntity<ClassFormResponse> create(@Valid @RequestBody FormRequest request) {
        ClassFormResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/forms/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('CR','TEACHER','ADMIN')")
    public ClassFormResponse update(@PathVariable Long id, @Valid @RequestBody FormRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('CR','TEACHER','ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('STUDENT','CR')")
    public ResponseEntity<FormSubmissionResponse> submit(@PathVariable Long id) {
        FormSubmissionResponse created = service.submit(id);
        return ResponseEntity.created(URI.create("/api/v1/forms/" + id + "/submit")).body(created);
    }

    @DeleteMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('STUDENT','CR')")
    public ResponseEntity<Void> unsubmit(@PathVariable Long id) {
        service.unsubmit(id);
        return ResponseEntity.noContent().build();
    }
}
