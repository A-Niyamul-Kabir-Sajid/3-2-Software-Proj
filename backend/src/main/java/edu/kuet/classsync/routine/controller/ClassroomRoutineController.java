package edu.kuet.classsync.routine.controller;

import edu.kuet.classsync.routine.dto.RoutineCopyPreview;
import edu.kuet.classsync.routine.dto.RoutineCopyRequest;
import edu.kuet.classsync.routine.dto.RoutineExceptionRequest;
import edu.kuet.classsync.routine.dto.RoutineExceptionResponse;
import edu.kuet.classsync.routine.dto.SectionHistoryItem;
import edu.kuet.classsync.routine.dto.SectionRoutineMetaResponse;
import edu.kuet.classsync.routine.dto.SectionRoutineResponse;
import edu.kuet.classsync.routine.dto.SectionRoutineSlotRequest;
import edu.kuet.classsync.routine.dto.SectionRoutineSlotResponse;
import edu.kuet.classsync.routine.service.SectionRoutineService;
import edu.kuet.classsync.subject.dto.SubjectRequest;
import edu.kuet.classsync.subject.dto.SubjectResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Classroom-scoped endpoints for section routines, dated exceptions, selective section copy, and undo/redo. */
@RestController
@RequestMapping("/api/v1/classrooms/{roomId}/routine")
public class ClassroomRoutineController {

    public record Transition(@NotNull Long revision) { }

    private final SectionRoutineService service;

    public ClassroomRoutineController(SectionRoutineService service) {
        this.service = service;
    }

    @GetMapping
    public SectionRoutineResponse getSectionRoutine(
            @PathVariable Long roomId,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekOf) {
        return service.getSectionRoutine(roomId, sectionId, weekOf);
    }

    @GetMapping("/meta")
    public SectionRoutineMetaResponse meta(@PathVariable Long roomId) {
        return service.getMeta(roomId);
    }

    @PostMapping("/subjects")
    public ResponseEntity<SubjectResponse> createSubject(
            @PathVariable Long roomId,
            @Valid @RequestBody SubjectRequest request) {
        SubjectResponse created = service.createSubject(roomId, request);
        return ResponseEntity.created(URI.create("/api/v1/subjects/" + created.id())).body(created);
    }

    @PostMapping("/slots")
    public ResponseEntity<SectionRoutineSlotResponse> createSlot(
            @PathVariable Long roomId,
            @Valid @RequestBody SectionRoutineSlotRequest request) {
        SectionRoutineSlotResponse created = service.createSlot(roomId, request);
        return ResponseEntity.created(URI.create("/api/v1/classrooms/" + roomId + "/routine/slots/" + created.id()))
                .body(created);
    }

    @PutMapping("/slots/{slotId}")
    public SectionRoutineSlotResponse updateSlot(
            @PathVariable Long roomId,
            @PathVariable Long slotId,
            @Valid @RequestBody SectionRoutineSlotRequest request) {
        return service.updateSlot(roomId, slotId, request);
    }

    @DeleteMapping("/slots/{slotId}")
    public ResponseEntity<Void> deleteSlot(@PathVariable Long roomId, @PathVariable Long slotId) {
        service.deleteSlot(roomId, slotId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/slots/{slotId}/exceptions")
    public RoutineExceptionResponse upsertException(
            @PathVariable Long roomId,
            @PathVariable Long slotId,
            @Valid @RequestBody RoutineExceptionRequest request) {
        return service.upsertException(roomId, slotId, request);
    }

    @DeleteMapping("/exceptions/{exceptionId}")
    public ResponseEntity<Void> deleteException(@PathVariable Long roomId, @PathVariable Long exceptionId) {
        service.deleteException(roomId, exceptionId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/copy/preview")
    public RoutineCopyPreview previewCopy(
            @PathVariable Long roomId,
            @Valid @RequestBody RoutineCopyRequest request) {
        return service.previewCopy(roomId, request);
    }

    @PostMapping("/copy")
    public SectionRoutineResponse executeCopy(
            @PathVariable Long roomId,
            @Valid @RequestBody RoutineCopyRequest request) {
        return service.executeCopy(roomId, request);
    }

    @GetMapping("/history")
    public List<SectionHistoryItem> history(@PathVariable Long roomId) {
        return service.history(roomId);
    }

    @PostMapping("/history/{changeId}/{direction:undo|redo}")
    public SectionRoutineResponse transition(
            @PathVariable Long roomId,
            @PathVariable Long changeId,
            @PathVariable String direction,
            @Valid @RequestBody Transition input,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekOf) {
        return service.transition(roomId, changeId, input.revision(), "redo".equals(direction), sectionId, weekOf);
    }
}
