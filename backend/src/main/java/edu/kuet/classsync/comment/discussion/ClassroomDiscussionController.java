package edu.kuet.classsync.comment.discussion;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Classroom-scoped REST endpoints for E13 threaded public and private assignment discussions. */
@RestController
@RequestMapping("/api/v1/classrooms/{roomId}")
public class ClassroomDiscussionController {

    private final ClassroomDiscussionService discussionService;

    public ClassroomDiscussionController(ClassroomDiscussionService discussionService) {
        this.discussionService = discussionService;
    }

    @GetMapping("/assignments/{assignmentId}/discussion/recipients")
    public List<DiscussionParticipant> listRecipients(
            @PathVariable Long roomId,
            @PathVariable Long assignmentId) {
        return discussionService.listEligibleRecipients(roomId, assignmentId);
    }

    @GetMapping("/assignments/{assignmentId}/comments")
    public DiscussionThreadResponse listComments(
            @PathVariable Long roomId,
            @PathVariable Long assignmentId,
            @RequestParam(defaultValue = "") String q) {
        return discussionService.getDiscussion(roomId, assignmentId, q);
    }

    @PostMapping("/assignments/{assignmentId}/comments")
    public ResponseEntity<ClassroomCommentResponse> createComment(
            @PathVariable Long roomId,
            @PathVariable Long assignmentId,
            @Valid @RequestBody ClassroomCommentRequest request) {
        ClassroomCommentResponse created = discussionService.createComment(roomId, assignmentId, request);
        return ResponseEntity.created(
                        URI.create("/api/v1/classrooms/" + roomId + "/comments/" + created.id()))
                .body(created);
    }

    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<Void> deleteComment(
            @PathVariable Long roomId,
            @PathVariable Long commentId) {
        discussionService.deleteComment(roomId, commentId);
        return ResponseEntity.noContent().build();
    }
}
