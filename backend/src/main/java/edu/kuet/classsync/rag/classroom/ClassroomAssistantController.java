package edu.kuet.classsync.rag.classroom;

import edu.kuet.classsync.rag.action.ActionStatus;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomActionPreview;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomActionSummary;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomActionTransitionResponse;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomAskRequest;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ClassroomAssistantReply;
import edu.kuet.classsync.rag.classroom.ClassroomAssistantDtos.ConfirmActionRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Classroom-scoped E14 assistant Q&A, action previews, confirmations, and undo/redo endpoints. */
@RestController
@RequestMapping("/api/v1/classrooms/{roomId}/assistant")
public class ClassroomAssistantController {

    private final ClassroomAssistantService service;

    public ClassroomAssistantController(ClassroomAssistantService service) {
        this.service = service;
    }

    @PostMapping("/ask")
    public ClassroomAssistantReply ask(
            @PathVariable Long roomId,
            @Valid @RequestBody ClassroomAskRequest request) {
        return service.ask(roomId, request);
    }

    @PostMapping("/actions/{id}/confirm")
    public ClassroomActionTransitionResponse confirm(
            @PathVariable Long roomId,
            @PathVariable Long id,
            @RequestBody(required = false) ConfirmActionRequest request) {
        String previewHash = request == null ? null : request.previewHash();
        return service.confirm(roomId, id, previewHash);
    }

    @PostMapping("/actions/{id}/repreview")
    public ClassroomActionPreview repreview(
            @PathVariable Long roomId,
            @PathVariable Long id) {
        return service.repreview(roomId, id);
    }

    @PostMapping("/actions/{id}/cancel")
    public ClassroomActionTransitionResponse cancel(
            @PathVariable Long roomId,
            @PathVariable Long id) {
        return service.cancel(roomId, id);
    }

    @PostMapping("/actions/{id}/undo")
    public ClassroomActionTransitionResponse undo(
            @PathVariable Long roomId,
            @PathVariable Long id) {
        return service.undo(roomId, id);
    }

    @PostMapping("/actions/{id}/redo")
    public ClassroomActionTransitionResponse redo(
            @PathVariable Long roomId,
            @PathVariable Long id) {
        return service.redo(roomId, id);
    }

    @GetMapping("/actions")
    public List<ClassroomActionSummary> listActions(
            @PathVariable Long roomId,
            @RequestParam(defaultValue = "PENDING") ActionStatus status) {
        return service.listActions(roomId, status);
    }
}
