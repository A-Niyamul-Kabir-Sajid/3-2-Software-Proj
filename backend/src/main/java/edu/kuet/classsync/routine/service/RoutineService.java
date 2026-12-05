package edu.kuet.classsync.routine.service;

import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.routine.dto.RoutineSlotRequest;
import edu.kuet.classsync.routine.dto.RoutineSlotResponse;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.mapper.RoutineMapper;
import edu.kuet.classsync.routine.history.RoutineHistory;
import edu.kuet.classsync.routine.history.RoutineChange;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Routine slot CRUD with overlap validation, Memento undo snapshots, and cache invalidation. */
@Service
public class RoutineService {

    private final RoutineSlotRepository routineSlotRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;
    private final RoutineHistory history;
    private final CachingRoutineServiceProxy cacheProxy;

    public RoutineService(RoutineSlotRepository routineSlotRepository,
                          SubjectRepository subjectRepository,
                          UserRepository userRepository,
                          RoutineHistory history,
                          CachingRoutineServiceProxy cacheProxy) {
        this.routineSlotRepository = routineSlotRepository;
        this.subjectRepository = subjectRepository;
        this.userRepository = userRepository;
        this.history = history;
        this.cacheProxy = cacheProxy;
    }

    @Transactional(readOnly = true)
    public RoutineSlotResponse getSlot(Long id) {
        return RoutineMapper.toSlotResponse(findSlot(id));
    }

    @Transactional
    public RoutineSlotResponse createSlot(RoutineSlotRequest request) {
        var ctx = history.lock();
        validateTimeRange(request.startTime(), request.endTime());
        checkOverlap(request.day(), request.startTime(), request.endTime(), null);
        Subject subject = findSubject(request.subjectId());
        User teacher = resolveTeacher(request.teacherId());

        RoutineSlot saved = routineSlotRepository.save(new RoutineSlot(
                request.day(),
                request.startTime(),
                request.endTime(),
                request.room().trim(),
                subject,
                teacher));
        history.record(ctx, saved.getId(), null, snapshot(saved));
        cacheProxy.invalidate();
        return RoutineMapper.toSlotResponse(saved);
    }

    @Transactional
    public RoutineSlotResponse updateSlot(Long id, RoutineSlotRequest request) {
        return updateMatching(id, null, request);
    }

    @Transactional
    public RoutineSlotResponse updateMatching(Long id, RoutineSlotRequest expected, RoutineSlotRequest request) {
        var ctx = history.lock();
        RoutineSlot slot = findSlot(id);
        if (expected != null && !snapshot(slot).equals(expected)) throw new ConflictException("The preview is out of date");
        var before = snapshot(slot);
        validateTimeRange(request.startTime(), request.endTime());
        checkOverlap(request.day(), request.startTime(), request.endTime(), id);
        Subject subject = findSubject(request.subjectId());
        User teacher = resolveTeacher(request.teacherId());

        slot.setDay(request.day());
        slot.setStartTime(request.startTime());
        slot.setEndTime(request.endTime());
        slot.setRoom(request.room().trim());
        slot.setSubject(subject);
        slot.setTeacher(teacher);
        history.record(ctx, id, before, snapshot(slot));
        cacheProxy.invalidate();
        return RoutineMapper.toSlotResponse(slot);
    }

    @Transactional
    public void deleteSlot(Long id) {
        var ctx = history.lock();
        RoutineSlot slot = findSlot(id);
        var before = snapshot(slot);
        routineSlotRepository.delete(slot);
        history.record(ctx, id, before, null);
        cacheProxy.invalidate();
    }

    @Transactional
    public void undo() {
        applyOperation(history.latest(history.lock()), false);
    }

    @Transactional
    public List<RoutineHistory.Preview> history() {
        return history.list(history.lock());
    }

    @Transactional
    public void transition(Long id, long revision, boolean redo) {
        RoutineChange change = history.owned(history.lock(), id);
        RoutineChange.State target = redo ? RoutineChange.State.APPLIED : RoutineChange.State.UNDONE;
        if (change.state == target && change.revision == revision + 1) return;
        if (change.revision != revision || change.state == target) throw new ConflictException("Refresh the action preview");
        applyOperation(change, redo);
    }

    private void applyOperation(RoutineChange change, boolean redo) {
        for (RoutineChange member : history.operation(change, redo)) {
            if (!member.actorId.equals(change.actorId) || !member.roomId.equals(change.roomId) || member.state !=
                    (redo ? RoutineChange.State.UNDONE : RoutineChange.State.APPLIED))
                throw new ConflictException("The grouped change can no longer be reversed");
            apply(member, redo);
            routineSlotRepository.flush();
        }
    }

    private void apply(RoutineChange change, boolean redo) {
        history.checkOrder(change, redo);
        RoutineSlotRequest expected = history.decode(redo ? change.beforeJson : change.afterJson);
        RoutineSlotRequest target = history.decode(redo ? change.afterJson : change.beforeJson);
        RoutineSlot slot = routineSlotRepository.findById(change.slotId).orElse(null);
        if (!Objects.equals(slot == null ? null : snapshot(slot), expected))
            throw new ConflictException("This slot has changed since the preview");
        if (target == null) {
            routineSlotRepository.delete(slot);
        } else {
            checkOverlap(target.day(), target.startTime(), target.endTime(), change.slotId);
            Subject subject = findSubject(target.subjectId());
            User teacher = resolveTeacher(target.teacherId());
            if (slot == null) {
                history.restore(change.slotId, target);
            } else {
                slot.setDay(target.day());
                slot.setStartTime(target.startTime());
                slot.setEndTime(target.endTime());
                slot.setRoom(target.room());
                slot.setSubject(subject);
                slot.setTeacher(teacher);
            }
        }
        change.state = redo ? RoutineChange.State.APPLIED : RoutineChange.State.UNDONE;
        cacheProxy.invalidate();
    }

    private static RoutineSlotRequest snapshot(RoutineSlot slot) {
        return new RoutineSlotRequest(slot.getDay(), slot.getStartTime(), slot.getEndTime(), slot.getRoom(),
                slot.getSubject().getId(), slot.getTeacher() == null ? null : slot.getTeacher().getId());
    }

    private RoutineSlot findSlot(Long id) {
        return routineSlotRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("RoutineSlot", id));
    }

    private Subject findSubject(Long subjectId) {
        return subjectRepository.findById(subjectId)
                .orElseThrow(() -> new ResourceNotFoundException("Subject", subjectId));
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    private User resolveTeacher(Long teacherId) {
        if (teacherId == null) {
            return null;
        }
        User user = findUser(teacherId);
        if (!user.hasRole(RoleName.TEACHER)) {
            throw new BadRequestException("User " + teacherId + " does not have TEACHER role");
        }
        return user;
    }

    private static void validateTimeRange(LocalTime start, LocalTime end) {
        if (!end.isAfter(start)) {
            throw new BadRequestException("endTime must be after startTime");
        }
    }

    private void checkOverlap(DayOfWeek day, LocalTime start, LocalTime end, Long excludeSlotId) {
        boolean overlaps = routineSlotRepository.findByDay(day).stream()
                .filter(existing -> existing.getClassroom() == null)
                .filter(existing -> !Objects.equals(existing.getId(), excludeSlotId))
                .anyMatch(existing -> existing.overlaps(start, end));
        if (overlaps) {
            throw new ConflictException("Routine slot overlaps with an existing slot on " + day);
        }
    }
}
