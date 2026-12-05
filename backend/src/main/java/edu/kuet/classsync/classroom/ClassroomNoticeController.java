package edu.kuet.classsync.classroom;

import edu.kuet.classsync.common.dto.PageResponse;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.notice.dto.NoticeRequest;
import edu.kuet.classsync.notice.dto.NoticeResponse;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.notice.mapper.NoticeMapper;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.user.entity.RoleName;
import jakarta.validation.Valid;
import java.util.Locale;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/classrooms/{roomId}/notices")
@Transactional(readOnly = true)
public class ClassroomNoticeController {
    private final ClassroomService classrooms;
    private final NoticeRepository notices;

    ClassroomNoticeController(ClassroomService classrooms, NoticeRepository notices) {
        this.classrooms = classrooms;
        this.notices = notices;
    }

    @GetMapping
    public PageResponse<NoticeResponse> list(@PathVariable Long roomId, @RequestParam(defaultValue = "") String q, Pageable page) {
        classrooms.manager(roomId);
        return PageResponse.of(notices.inRoom(roomId, "%" + q.strip().toLowerCase(Locale.ROOT) + "%", page), NoticeMapper::toResponse);
    }

    @GetMapping("/{id}")
    public NoticeResponse get(@PathVariable Long roomId, @PathVariable Long id) {
        classrooms.manager(roomId);
        return NoticeMapper.toResponse(notices.findByIdAndClassroomId(id, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Notice", id)));
    }

    @PostMapping
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public NoticeResponse create(@PathVariable Long roomId, @Valid @RequestBody NoticeRequest input) {
        ClassroomMember member = classrooms.manager(roomId);
        if (member.role != RoleName.CR && member.role != RoleName.TEACHER) throw new ForbiddenOperationException("Classroom staff required");
        Notice notice = new Notice(input.title().strip(), input.body() == null ? "" : input.body().strip(), input.pinned(), member.user, member.room);
        return NoticeMapper.toResponse(notices.save(notice));
    }
}
