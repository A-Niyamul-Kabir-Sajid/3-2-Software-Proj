package edu.kuet.classsync.classroom;

import edu.kuet.classsync.classroom.feed.ClassroomCourseworkService;
import edu.kuet.classsync.classroom.feed.ClassroomNoticeRequest;
import edu.kuet.classsync.classroom.feed.ClassroomNoticeResponse;
import edu.kuet.classsync.common.dto.PageResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/classrooms/{roomId}/notices")
public class ClassroomNoticeController {

    private final ClassroomCourseworkService courseworkService;

    ClassroomNoticeController(ClassroomCourseworkService courseworkService) {
        this.courseworkService = courseworkService;
    }

    @GetMapping
    public PageResponse<ClassroomNoticeResponse> list(
            @PathVariable Long roomId,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Boolean noSubject,
            Pageable page) {
        List<ClassroomNoticeResponse> filtered = courseworkService.listNotices(roomId, sectionId, subjectId, noSubject, q);
        int start = (int) Math.min(page.getOffset(), filtered.size());
        int end = (int) Math.min((long) start + page.getPageSize(), filtered.size());
        return PageResponse.of(new PageImpl<>(filtered.subList(start, end), page, filtered.size()), n -> n);
    }

    @GetMapping("/{id}")
    public ClassroomNoticeResponse get(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.getNotice(roomId, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClassroomNoticeResponse create(@PathVariable Long roomId, @Valid @RequestBody ClassroomNoticeRequest input) {
        return courseworkService.createNotice(roomId, input);
    }

    @PutMapping("/{id}")
    public ClassroomNoticeResponse update(
            @PathVariable Long roomId,
            @PathVariable Long id,
            @Valid @RequestBody ClassroomNoticeRequest input) {
        return courseworkService.updateNotice(roomId, id, input);
    }

    @PostMapping("/{id}/archive")
    public ClassroomNoticeResponse archive(@PathVariable Long roomId, @PathVariable Long id) {
        return courseworkService.archiveNotice(roomId, id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long roomId, @PathVariable Long id) {
        courseworkService.deleteNotice(roomId, id);
        return ResponseEntity.noContent().build();
    }
}
