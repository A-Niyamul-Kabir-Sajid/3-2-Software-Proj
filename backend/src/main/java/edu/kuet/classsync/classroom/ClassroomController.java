package edu.kuet.classsync.classroom;

import edu.kuet.classsync.user.entity.RoleName;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/classrooms")
public class ClassroomController {
    record Create(@NotBlank @Size(max=100) String name, @NotNull RoleName role) {}
    record Join(@NotBlank String key) {}
    record SectionName(@NotBlank @Size(max=100) String name) {}
    record LeaveRequest(@Email String successorEmail) {}
    @GetMapping("/{roomId}")
    public ClassroomService.Workspace workspace(@PathVariable Long roomId) { return service.workspace(roomId); }
    @PostMapping("/{roomId}/sections")
    @ResponseStatus(HttpStatus.CREATED)
    public void addSection(@PathVariable Long roomId, @Valid @RequestBody SectionName input) { service.addSection(roomId, input.name()); }
    @PostMapping("/{roomId}/sections/{sectionId}/select")
    public void selectSection(@PathVariable Long roomId, @PathVariable Long sectionId) { service.selectSection(roomId, sectionId); }
    @PostMapping("/{roomId}/teacher-invite")
    public ClassroomService.Invitation invite(@PathVariable Long roomId) { return service.invite(roomId); }
    @PostMapping("/{roomId}/teacher-invite/revoke")
    public void revoke(@PathVariable Long roomId) { service.revoke(roomId); }
    @PostMapping("/teacher-invite/redeem")
    public ClassroomService.Room redeem(@Valid @RequestBody Join input) { return service.redeem(input.key()); }
    @PostMapping("/{roomId}/student-key/rotate")
    public void rotate(@PathVariable Long roomId) { service.rotate(roomId); }
    record Appoint(@NotBlank @Email String email) {}
    private final ClassroomService service;
    ClassroomController(ClassroomService service) { this.service = service; }

    @GetMapping
    public List<ClassroomService.Room> mine() { return service.mine(); }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClassroomService.Room create(@Valid @RequestBody Create input) { return service.create(input.name(), input.role()); }
    @PostMapping("/join")
    public ClassroomService.Room join(@Valid @RequestBody Join input) { return service.request(input.key()); }
    @GetMapping("/{roomId}/requests")
    public List<ClassroomService.Applicant> pending(@PathVariable Long roomId) { return service.pending(roomId); }
    @PostMapping("/{roomId}/requests/{userId}/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void approve(@PathVariable Long roomId, @PathVariable Long userId) { service.approve(roomId, userId); }
    @PostMapping("/{roomId}/representatives")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void appoint(@PathVariable Long roomId, @Valid @RequestBody Appoint input) { service.appoint(roomId, input.email()); }
    @PostMapping("/{roomId}/leave")
    public ClassroomService.LeaveResult leave(
            @PathVariable Long roomId,
            @Valid @RequestBody(required = false) LeaveRequest input) {
        return service.leave(roomId, input == null ? null : input.successorEmail());
    }
}
