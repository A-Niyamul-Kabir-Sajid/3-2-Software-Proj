package edu.kuet.classsync.poll;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Classroom-scoped polling endpoints supporting anonymous/named voting and after-vote/after-close totals. */
@RestController
@RequestMapping("/api/v1/classrooms/{roomId}/polls")
public class ClassroomPollController {

    private final ClassroomPollService service;

    public ClassroomPollController(ClassroomPollService service) {
        this.service = service;
    }

    @GetMapping
    public List<PollResponse> list(
            @PathVariable Long roomId,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Boolean noSubject,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return service.list(roomId, sectionId, subjectId, noSubject, includeArchived);
    }

    @GetMapping("/{pollId}")
    public PollResponse get(@PathVariable Long roomId, @PathVariable Long pollId) {
        return service.get(roomId, pollId);
    }

    @PostMapping
    public ResponseEntity<PollResponse> create(
            @PathVariable Long roomId,
            @Valid @RequestBody PollCreateRequest request) {
        PollResponse created = service.create(roomId, request);
        return ResponseEntity.created(URI.create("/api/v1/classrooms/" + roomId + "/polls/" + created.id()))
                .body(created);
    }

    @PostMapping("/{pollId}/vote")
    public PollResponse vote(
            @PathVariable Long roomId,
            @PathVariable Long pollId,
            @Valid @RequestBody PollVoteRequest request) {
        return service.vote(roomId, pollId, request);
    }

    @PostMapping("/{pollId}/close")
    public PollResponse close(@PathVariable Long roomId, @PathVariable Long pollId) {
        return service.close(roomId, pollId);
    }

    @PostMapping("/{pollId}/archive")
    public PollResponse archive(@PathVariable Long roomId, @PathVariable Long pollId) {
        return service.archive(roomId, pollId);
    }
}
