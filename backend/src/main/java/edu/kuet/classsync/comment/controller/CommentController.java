package edu.kuet.classsync.comment.controller;

import edu.kuet.classsync.comment.dto.CommentRequest;
import edu.kuet.classsync.comment.dto.CommentResponse;
import edu.kuet.classsync.comment.service.CommentService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CommentController {

    private final CommentService service;

    public CommentController(CommentService service) {
        this.service = service;
    }

    @GetMapping("/assignments/{id}/comments")
    public List<CommentResponse> list(@PathVariable Long id) {
        return service.list(id);
    }

    @PostMapping("/assignments/{id}/comments")
    public ResponseEntity<CommentResponse> create(@PathVariable Long id,
                                                  @Valid @RequestBody CommentRequest request) {
        CommentResponse created = service.create(id, request);
        return ResponseEntity.created(URI.create("/api/v1/comments/" + created.id())).body(created);
    }

    @DeleteMapping("/comments/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
