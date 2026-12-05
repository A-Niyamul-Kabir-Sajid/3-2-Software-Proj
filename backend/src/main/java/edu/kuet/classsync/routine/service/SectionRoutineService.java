package edu.kuet.classsync.routine.service;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationService;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.routine.dto.CopyScope;
import edu.kuet.classsync.routine.dto.RoutineCopyPreview;
import edu.kuet.classsync.routine.dto.RoutineCopyRequest;
import edu.kuet.classsync.routine.dto.RoutineExceptionRequest;
import edu.kuet.classsync.routine.dto.RoutineExceptionResponse;
import edu.kuet.classsync.routine.dto.RoutineSlotRequest;
import edu.kuet.classsync.routine.dto.RoutineSlotResponse;
import edu.kuet.classsync.routine.dto.SectionHistoryItem;
import edu.kuet.classsync.routine.dto.SectionRoutineMetaResponse;
import edu.kuet.classsync.routine.dto.SectionRoutineResponse;
import edu.kuet.classsync.routine.dto.SectionRoutineResponse.DayGroup;
import edu.kuet.classsync.routine.dto.SectionRoutineSlotRequest;
import edu.kuet.classsync.routine.dto.SectionRoutineSlotResponse;
import edu.kuet.classsync.routine.dto.TeacherConflict;
import edu.kuet.classsync.routine.entity.RoutineException;
import edu.kuet.classsync.routine.entity.RoutineExceptionType;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.history.RoutineChange;
import edu.kuet.classsync.routine.history.RoutineHistory;
import edu.kuet.classsync.routine.mapper.RoutineMapper;
import edu.kuet.classsync.routine.repository.RoutineExceptionRepository;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.subject.dto.SubjectRequest;
import edu.kuet.classsync.subject.dto.SubjectResponse;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.mapper.SubjectMapper;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Classroom-scoped section routine service with recurring slots, single-date exceptions,
 * cross-section teacher conflict flags, selective section copy, and durable E10 undo/redo.
 */
@Service
public class SectionRoutineService {

    private static final Comparator<DayOfWeek> SUNDAY_FIRST =
            Comparator.comparingInt(d -> d.getValue() % 7);

    private final ClassroomService classrooms;
    private final RoutineSlotRepository slotRepository;
    private final RoutineExceptionRepository exceptionRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;
    private final RoutineHistory history;
    private final CachingRoutineServiceProxy cacheProxy;
    private final ClassroomNotificationService notificationService;

    public SectionRoutineService(
            ClassroomService classrooms,
            RoutineSlotRepository slotRepository,
            RoutineExceptionRepository exceptionRepository,
            SubjectRepository subjectRepository,
            UserRepository userRepository,
            RoutineHistory history,
            CachingRoutineServiceProxy cacheProxy,
            ClassroomNotificationService notificationService) {
        this.classrooms = classrooms;
        this.slotRepository = slotRepository;
        this.exceptionRepository = exceptionRepository;
        this.subjectRepository = subjectRepository;
        this.userRepository = userRepository;
        this.history = history;
        this.cacheProxy = cacheProxy;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public SectionRoutineResponse getSectionRoutine(Long roomId, Long requestedSectionId, LocalDate weekOf) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        ClassSection section = resolveTargetSection(roomId, requestedSectionId, actor);
        LocalDate weekStart = weekOf == null ? null : weekOf.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        return cacheProxy.getSectionWeek(roomId, section.getId(), weekStart,
                () -> buildSectionRoutine(roomId, section, weekStart));
    }

    @Transactional(readOnly = true)
    public SectionRoutineMetaResponse getMeta(Long roomId) {
        classrooms.requireMember(roomId);
        List<ClassroomService.Section> sections = classrooms.listSections(roomId).stream()
                .map(s -> new ClassroomService.Section(s.getId(), s.getName()))
                .toList();
        List<RoutineSlotResponse.SubjectSummary> subjects = subjectRepository.findAllByOrderByCodeAsc().stream()
                .map(RoutineMapper::toSubjectSummary)
                .toList();
        List<RoutineSlotResponse.TeacherSummary> teachers = classrooms.listTeachers(roomId).stream()
                .map(RoutineMapper::toTeacherSummary)
                .toList();
        return new SectionRoutineMetaResponse(sections, subjects, teachers);
    }

    @Transactional
    public SubjectResponse createSubject(Long roomId, SubjectRequest request) {
        classrooms.requireCrMember(roomId);
        String code = request.code().trim();
        if (subjectRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Subject code '" + code + "' already exists");
        }
        Set<User> teachers = new LinkedHashSet<>();
        if (request.teacherIds() != null) {
            for (Long teacherId : request.teacherIds()) {
                teachers.add(resolveTeacher(roomId, teacherId));
            }
        }
        return SubjectMapper.toResponse(subjectRepository.save(new Subject(code, request.title().trim(), teachers)));
    }

    @Transactional
    public SectionRoutineSlotResponse createSlot(Long roomId, SectionRoutineSlotRequest request) {
        ClassroomMember actor = classrooms.requireCrMember(roomId);
        var ctx = history.lock(roomId);
        ClassSection section = classrooms.requireSection(roomId, request.sectionId());
        validateTimeRange(request.startTime(), request.endTime());
        checkSectionOverlap(roomId, section.getId(), request.day(), request.startTime(), request.endTime(), null);
        Subject subject = findSubject(request.subjectId());
        User teacher = resolveTeacher(roomId, request.teacherId());

        RoutineSlot saved = slotRepository.save(new RoutineSlot(
                actor.getRoom(),
                section,
                request.day(),
                request.startTime(),
                request.endTime(),
                request.room().trim(),
                subject,
                teacher));

        String summary = "Added " + subject.getCode() + " in " + section.getName()
                + " (" + request.day() + " " + request.startTime() + "-" + request.endTime() + ")";
        history.record(ctx, section.getId(), saved.getId(), null, snapshot(saved), summary);
        invalidateCacheAfterSlotMutation(roomId, section.getId(), teacher != null);

        List<RoutineSlot> roomSlots = slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(roomId);
        return toSlotResponse(saved, null, null, findTeacherConflictsForSlot(
                saved.getId(), section.getId(), saved.getDay(), saved.getStartTime(), saved.getEndTime(),
                saved.getTeacher(), roomSlots));
    }

    @Transactional
    public SectionRoutineSlotResponse updateSlot(Long roomId, Long slotId, SectionRoutineSlotRequest request) {
        return updateSlot(roomId, slotId, request, true);
    }

    @Transactional
    public SectionRoutineSlotResponse updateSlot(
            Long roomId, Long slotId, SectionRoutineSlotRequest request, boolean notify) {
        ClassroomMember actor = classrooms.requireCrMember(roomId);
        var ctx = history.lock(roomId);
        RoutineSlot slot = findRoomSlot(roomId, slotId);
        Long oldSectionId = slot.getSection().getId();
        boolean hadTeacher = slot.getTeacher() != null;
        var before = snapshot(slot);

        ClassSection targetSection = classrooms.requireSection(roomId, request.sectionId());
        validateTimeRange(request.startTime(), request.endTime());
        checkSectionOverlap(roomId, targetSection.getId(), request.day(), request.startTime(), request.endTime(), slotId);
        Subject subject = findSubject(request.subjectId());
        User teacher = resolveTeacher(roomId, request.teacherId());

        slot.setSection(targetSection);
        slot.setDay(request.day());
        slot.setStartTime(request.startTime());
        slot.setEndTime(request.endTime());
        slot.setRoom(request.room().trim());
        slot.setSubject(subject);
        slot.setTeacher(teacher);

        String summary = "Updated " + subject.getCode() + " in " + targetSection.getName()
                + " (" + request.day() + " " + request.startTime() + "-" + request.endTime() + ")";
        history.record(ctx, targetSection.getId(), slotId, before, snapshot(slot), summary);

        if (hadTeacher || teacher != null || !Objects.equals(oldSectionId, targetSection.getId())) {
            cacheProxy.invalidateRoom(roomId);
        } else {
            cacheProxy.invalidateSection(roomId, targetSection.getId());
        }

        if (notify) {
            notificationService.publishIfAbsent(
                    actor.getRoom(),
                    targetSection,
                    actor.getUser(),
                    "ROUTINE_UPDATED",
                    "Routine updated (" + targetSection.getName() + ")",
                    summary,
                    "routine-slot:" + slotId + ":" + UUID.randomUUID());
        }

        List<RoutineSlot> roomSlots = slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(roomId);
        return toSlotResponse(slot, null, null, findTeacherConflictsForSlot(
                slot.getId(), targetSection.getId(), slot.getDay(), slot.getStartTime(), slot.getEndTime(),
                slot.getTeacher(), roomSlots));
    }

    @Transactional
    public void deleteSlot(Long roomId, Long slotId) {
        classrooms.requireCrMember(roomId);
        var ctx = history.lock(roomId);
        RoutineSlot slot = findRoomSlot(roomId, slotId);
        Long sectionId = slot.getSection().getId();
        boolean hadTeacher = slot.getTeacher() != null;
        var before = snapshot(slot);
        String summary = "Deleted " + slot.getSubject().getCode() + " from " + slot.getSection().getName()
                + " (" + slot.getDay() + " " + slot.getStartTime() + "-" + slot.getEndTime() + ")";

        exceptionRepository.deleteBySlotId(slotId);
        slotRepository.delete(slot);
        history.record(ctx, sectionId, slotId, before, null, summary);
        invalidateCacheAfterSlotMutation(roomId, sectionId, hadTeacher);
    }

    @Transactional
    public RoutineExceptionResponse upsertException(Long roomId, Long slotId, RoutineExceptionRequest request) {
        return upsertException(roomId, slotId, request, true);
    }

    @Transactional
    public RoutineExceptionResponse upsertException(
            Long roomId, Long slotId, RoutineExceptionRequest request, boolean notify) {
        ClassroomMember actor = classrooms.requireCrMember(roomId);
        var ctx = history.lock(roomId);
        RoutineSlot slot = findRoomSlot(roomId, slotId);
        Classroom room = actor.getRoom();

        if (request.date().getDayOfWeek() != slot.getDay()) {
            throw new BadRequestException("Exception date " + request.date() + " must fall on " + slot.getDay());
        }

        LocalTime overrideStart = null;
        LocalTime overrideEnd = null;
        String overrideRoom = null;
        User overrideTeacher = null;

        if (request.type() == RoutineExceptionType.RESCHEDULED) {
            overrideStart = request.startTime() != null ? request.startTime() : slot.getStartTime();
            overrideEnd = request.endTime() != null ? request.endTime() : slot.getEndTime();
            validateTimeRange(overrideStart, overrideEnd);
            overrideRoom = request.room() != null && !request.room().isBlank()
                    ? request.room().trim() : slot.getRoom();
            overrideTeacher = request.teacherId() != null
                    ? resolveTeacher(roomId, request.teacherId()) : slot.getTeacher();
            checkDatedSectionOverlap(roomId, slot.getSection().getId(), request.date(),
                    overrideStart, overrideEnd, slotId);
        }

        String note = request.note() == null || request.note().isBlank() ? null : request.note().trim();
        RoutineException entity = exceptionRepository.findBySlotIdAndExceptionDate(slotId, request.date())
                .orElseGet(() -> new RoutineException(
                        room, slot.getSection(), slot, request.date(), request.type(),
                        null, null, null, null, null));

        entity.setType(request.type());
        entity.setOverrideStartTime(overrideStart);
        entity.setOverrideEndTime(overrideEnd);
        entity.setOverrideRoom(overrideRoom);
        entity.setOverrideTeacher(overrideTeacher);
        entity.setNote(note);

        RoutineException saved = exceptionRepository.saveAndFlush(entity);
        if (slot.getTeacher() != null || overrideTeacher != null) {
            cacheProxy.invalidateRoom(roomId);
        } else {
            cacheProxy.invalidateSection(roomId, slot.getSection().getId());
        }
        if (notify) {
            String msg = saved.getType() == RoutineExceptionType.CANCELLED
                    ? "Cancelled " + slot.getSubject().getCode() + " on " + saved.getExceptionDate()
                    : "Rescheduled " + slot.getSubject().getCode() + " on " + saved.getExceptionDate()
                            + " to " + saved.getOverrideStartTime() + "-" + saved.getOverrideEndTime();
            notificationService.publishIfAbsent(
                    room,
                    slot.getSection(),
                    actor.getUser(),
                    "ROUTINE_EXCEPTION",
                    "Routine exception (" + slot.getSection().getName() + ")",
                    msg,
                    "routine-ex:" + saved.getId() + ":" + saved.getType() + ":" + saved.getExceptionDate()
                            + ":" + Objects.toString(saved.getOverrideStartTime(), ""));
        }
        return toExceptionResponse(saved);
    }

    @Transactional
    public void deleteException(Long roomId, Long exceptionId) {
        classrooms.requireCrMember(roomId);
        history.lock(roomId);
        RoutineException exception = exceptionRepository.findByIdAndClassroomId(exceptionId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("RoutineException", exceptionId));
        Long sectionId = exception.getSection().getId();
        boolean hasTeacher = exception.getOverrideTeacher() != null || exception.getSlot().getTeacher() != null;
        exceptionRepository.delete(exception);
        invalidateCacheAfterSlotMutation(roomId, sectionId, hasTeacher);
    }

    @Transactional(readOnly = true)
    public RoutineCopyPreview previewCopy(Long roomId, RoutineCopyRequest request) {
        classrooms.requireCrMember(roomId);
        CopyPlan plan = buildCopyPlan(roomId, request);
        return toCopyPreview(roomId, plan);
    }

    @Transactional
    public SectionRoutineResponse executeCopy(Long roomId, RoutineCopyRequest request) {
        ClassroomMember actor = classrooms.requireCrMember(roomId);
        var ctx = history.lock(roomId);
        CopyPlan plan = buildCopyPlan(roomId, request);

        if (!plan.toReplace().isEmpty() && !request.replaceConflicting()) {
            throw new ConflictException("Destination section has " + plan.toReplace().size()
                    + " overlapping slot(s); confirm replacement to proceed");
        }

        if (!plan.toReplace().isEmpty()) {
            List<Long> replaceIds = plan.toReplace().stream().map(RoutineSlot::getId).toList();
            exceptionRepository.deleteBySlotIdIn(replaceIds);
            for (RoutineSlot oldSlot : plan.toReplace()) {
                var before = snapshot(oldSlot);
                slotRepository.delete(oldSlot);
                history.record(ctx, plan.target().getId(), oldSlot.getId(), before, null,
                        "Replaced " + oldSlot.getSubject().getCode() + " in " + plan.target().getName()
                                + " during copy from " + plan.source().getName());
            }
            slotRepository.flush();
        }

        for (RoutineSlot sourceSlot : plan.selectedSource()) {
            RoutineSlot copied = slotRepository.save(new RoutineSlot(
                    actor.getRoom(),
                    plan.target(),
                    sourceSlot.getDay(),
                    sourceSlot.getStartTime(),
                    sourceSlot.getEndTime(),
                    sourceSlot.getRoom(),
                    sourceSlot.getSubject(),
                    sourceSlot.getTeacher()));
            history.record(ctx, plan.target().getId(), copied.getId(), null, snapshot(copied),
                    "Copied " + sourceSlot.getSubject().getCode() + " from " + plan.source().getName()
                            + " to " + plan.target().getName());
        }

        cacheProxy.invalidateRoom(roomId);
        notificationService.publishIfAbsent(
                actor.getRoom(),
                plan.target(),
                actor.getUser(),
                "ROUTINE_COPIED",
                "Routine copied to " + plan.target().getName(),
                "Copied " + plan.selectedSource().size() + " slot(s) from " + plan.source().getName()
                        + " to " + plan.target().getName(),
                "routine-copy:" + plan.target().getId() + ":" + UUID.randomUUID());
        return buildSectionRoutine(roomId, plan.target(), null);
    }

    @Transactional(readOnly = true)
    public List<SectionHistoryItem> history(Long roomId) {
        classrooms.requireCrMember(roomId);
        var ctx = new RoutineHistory.Context(roomId, classrooms.requireMember(roomId).getUser().getId());
        return history.listEntities(ctx).stream()
                .map(entry -> new SectionHistoryItem(
                        entry.getId(),
                        entry.operationId,
                        entry.sectionId,
                        entry.slotId,
                        entry.summary,
                        history.decode(entry.beforeJson),
                        history.decode(entry.afterJson),
                        entry.state,
                        entry.revision))
                .toList();
    }

    @Transactional
    public SectionRoutineResponse transition(Long roomId, Long changeId, long revision, boolean redo,
                                             Long activeSectionId, LocalDate weekOf) {
        ClassroomMember actor = classrooms.requireCrMember(roomId);
        var ctx = history.lock(roomId);
        RoutineChange change = history.owned(ctx, changeId);
        RoutineChange.State targetState = redo ? RoutineChange.State.APPLIED : RoutineChange.State.UNDONE;
        if (change.state == targetState && change.revision == revision + 1) {
            return getSectionRoutine(roomId, activeSectionId != null ? activeSectionId : change.sectionId, weekOf);
        }
        if (change.revision != revision || change.state == targetState) {
            throw new ConflictException("Refresh the action preview");
        }
        applyOperation(roomId, change, redo);
        cacheProxy.invalidateRoom(roomId);
        Long viewSectionId = activeSectionId != null ? activeSectionId : change.sectionId;
        ClassSection section = resolveTargetSection(roomId, viewSectionId, actor);
        LocalDate weekStart = weekOf == null ? null : weekOf.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        return cacheProxy.getSectionWeek(roomId, section.getId(), weekStart,
                () -> buildSectionRoutine(roomId, section, weekStart));
    }

    public List<TeacherConflict> previewTeacherConflicts(
            Long roomId, Long excludeSlotId, Long sectionId, DayOfWeek day,
            LocalTime start, LocalTime end, User teacher) {
        List<RoutineSlot> roomSlots = slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(roomId);
        return findTeacherConflictsForSlot(excludeSlotId, sectionId, day, start, end, teacher, roomSlots);
    }

    public void checkRecurringOverlap(Long roomId, Long sectionId, DayOfWeek day,
                                      LocalTime start, LocalTime end, Long excludeSlotId) {
        validateTimeRange(start, end);
        checkSectionOverlap(roomId, sectionId, day, start, end, excludeSlotId);
    }

    public void checkSingleDateOverlap(Long roomId, Long sectionId, LocalDate date,
                                       LocalTime start, LocalTime end, Long excludeSlotId) {
        validateTimeRange(start, end);
        checkDatedSectionOverlap(roomId, sectionId, date, start, end, excludeSlotId);
    }

    @Transactional(readOnly = true)
    public RoutineChange latestRecordedChangeForSlot(Long roomId, Long actorId, Long slotId) {
        slotRepository.flush();
        return history.listEntities(new RoutineHistory.Context(roomId, actorId)).stream()
                .filter(entry -> Objects.equals(entry.slotId, slotId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("RoutineChange for slot", slotId));
    }

    @Transactional(readOnly = true)
    public RoutineChange findChange(Long roomId, Long actorId, Long changeId) {
        slotRepository.flush();
        return history.owned(new RoutineHistory.Context(roomId, actorId), changeId);
    }

    private void applyOperation(Long roomId, RoutineChange root, boolean redo) {
        for (RoutineChange member : history.operation(root, redo)) {
            if (!member.actorId.equals(root.actorId) || !member.roomId.equals(root.roomId) || member.state
                    != (redo ? RoutineChange.State.UNDONE : RoutineChange.State.APPLIED)) {
                throw new ConflictException("The grouped change can no longer be reversed");
            }
            applyMember(roomId, member, redo);
            slotRepository.flush();
        }
    }

    private void applyMember(Long roomId, RoutineChange change, boolean redo) {
        history.checkOrder(change, redo);
        RoutineSlotRequest expected = history.decode(redo ? change.beforeJson : change.afterJson);
        RoutineSlotRequest target = history.decode(redo ? change.afterJson : change.beforeJson);
        RoutineSlot slot = slotRepository.findByIdAndClassroomId(change.slotId, roomId).orElse(null);
        if (!Objects.equals(slot == null ? null : snapshot(slot), expected)) {
            throw new ConflictException("This slot has changed since the preview");
        }
        if (target == null) {
            exceptionRepository.deleteBySlotId(change.slotId);
            slotRepository.delete(slot);
        } else {
            Long sectionId = change.sectionId != null ? change.sectionId
                    : (slot != null && slot.getSection() != null ? slot.getSection().getId() : null);
            if (sectionId == null) {
                throw new ConflictException("Cannot restore slot without section context");
            }
            ClassSection section = classrooms.requireSection(roomId, sectionId);
            checkSectionOverlap(roomId, section.getId(), target.day(), target.startTime(), target.endTime(), change.slotId);
            Subject subject = findSubject(target.subjectId());
            User teacher = resolveTeacher(roomId, target.teacherId());
            if (slot == null) {
                history.restore(change.slotId, roomId, section.getId(), target);
            } else {
                slot.setSection(section);
                slot.setDay(target.day());
                slot.setStartTime(target.startTime());
                slot.setEndTime(target.endTime());
                slot.setRoom(target.room());
                slot.setSubject(subject);
                slot.setTeacher(teacher);
            }
        }
        change.state = redo ? RoutineChange.State.APPLIED : RoutineChange.State.UNDONE;
    }

    private SectionRoutineResponse buildSectionRoutine(Long roomId, ClassSection section, LocalDate weekStart) {
        List<RoutineSlot> sectionSlots = slotRepository.findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(
                roomId, section.getId());
        List<RoutineSlot> allRoomSlots = slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(roomId);
        Map<Long, RoutineException> exceptionsBySlotId = new HashMap<>();
        LocalDate weekEnd = null;
        if (weekStart != null) {
            weekEnd = weekStart.plusDays(6);
            exceptionRepository.findByClassroomIdAndSectionIdAndExceptionDateBetween(
                    roomId, section.getId(), weekStart, weekEnd)
                    .forEach(ex -> exceptionsBySlotId.put(ex.getSlot().getId(), ex));
        }

        Map<DayOfWeek, List<SectionRoutineSlotResponse>> byDay = new LinkedHashMap<>();
        List<TeacherConflict> allConflicts = new ArrayList<>();
        int activeCount = 0;

        for (RoutineSlot slot : sectionSlots) {
            LocalDate slotDate = weekStart == null ? null : weekStart.plusDays(slot.getDay().getValue() % 7);
            RoutineException ex = exceptionsBySlotId.get(slot.getId());
            boolean cancelled = ex != null && ex.getType() == RoutineExceptionType.CANCELLED;
            LocalTime effectiveStart = ex != null && ex.getType() == RoutineExceptionType.RESCHEDULED
                    ? ex.getOverrideStartTime() : slot.getStartTime();
            LocalTime effectiveEnd = ex != null && ex.getType() == RoutineExceptionType.RESCHEDULED
                    ? ex.getOverrideEndTime() : slot.getEndTime();
            User effectiveTeacher = ex != null && ex.getType() == RoutineExceptionType.RESCHEDULED
                    ? ex.getOverrideTeacher() : slot.getTeacher();

            List<TeacherConflict> slotConflicts = cancelled ? List.of() : findTeacherConflictsForSlot(
                    slot.getId(), section.getId(), slot.getDay(), effectiveStart, effectiveEnd,
                    effectiveTeacher, allRoomSlots);
            allConflicts.addAll(slotConflicts);
            if (!cancelled) {
                activeCount++;
            }
            byDay.computeIfAbsent(slot.getDay(), ignored -> new ArrayList<>())
                    .add(toSlotResponse(slot, slotDate, ex, slotConflicts));
        }

        List<DayGroup> days = byDay.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(SUNDAY_FIRST))
                .map(e -> {
                    LocalDate d = weekStart == null ? null : weekStart.plusDays(e.getKey().getValue() % 7);
                    List<SectionRoutineSlotResponse> sortedSlots = e.getValue().stream()
                            .sorted(Comparator.comparing(SectionRoutineSlotResponse::start))
                            .toList();
                    return new DayGroup(e.getKey(), d, sortedSlots);
                })
                .toList();

        return new SectionRoutineResponse(
                roomId,
                section.getId(),
                section.getName(),
                weekStart,
                weekEnd,
                days,
                sectionSlots.size(),
                activeCount,
                allConflicts);
    }

    private CopyPlan buildCopyPlan(Long roomId, RoutineCopyRequest request) {
        if (Objects.equals(request.sourceSectionId(), request.targetSectionId())) {
            throw new BadRequestException("Source and destination sections must be different");
        }
        ClassSection source = classrooms.requireSection(roomId, request.sourceSectionId());
        ClassSection target = classrooms.requireSection(roomId, request.targetSectionId());

        List<RoutineSlot> sourceSlots = slotRepository.findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(
                roomId, source.getId());
        List<RoutineSlot> selectedSource = selectSourceSlots(sourceSlots, request);
        if (selectedSource.isEmpty()) {
            throw new BadRequestException("No matching slots found in source section");
        }

        List<RoutineSlot> targetSlots = slotRepository.findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(
                roomId, target.getId());
        List<RoutineSlot> toReplace = targetSlots.stream()
                .filter(existing -> selectedSource.stream().anyMatch(cand ->
                        cand.getDay() == existing.getDay()
                                && existing.overlaps(cand.getStartTime(), cand.getEndTime())))
                .toList();

        List<RoutineSlot> allRoomSlots = slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(roomId);
        Set<Long> replacedIds = toReplace.stream().map(RoutineSlot::getId).collect(Collectors.toSet());
        List<RoutineSlot> comparisonPool = allRoomSlots.stream()
                .filter(s -> !replacedIds.contains(s.getId()))
                .toList();

        List<TeacherConflict> copyConflicts = new ArrayList<>();
        for (RoutineSlot cand : selectedSource) {
            copyConflicts.addAll(findTeacherConflictsForSlot(
                    null, target.getId(), cand.getDay(), cand.getStartTime(), cand.getEndTime(),
                    cand.getTeacher(), comparisonPool));
        }
        return new CopyPlan(source, target, selectedSource, toReplace, copyConflicts, comparisonPool);
    }

    private static List<RoutineSlot> selectSourceSlots(List<RoutineSlot> sourceSlots, RoutineCopyRequest request) {
        if (request.scope() == CopyScope.WEEK) {
            return sourceSlots;
        }
        if (request.scope() == CopyScope.DAY) {
            if (request.day() == null) {
                throw new BadRequestException("Day is required when scope is DAY");
            }
            return sourceSlots.stream().filter(s -> s.getDay() == request.day()).toList();
        }
        if (request.slotIds() == null || request.slotIds().isEmpty()) {
            throw new BadRequestException("At least one slotId is required when scope is SLOTS");
        }
        Set<Long> wanted = Set.copyOf(request.slotIds());
        Map<Long, RoutineSlot> byId = sourceSlots.stream()
                .collect(Collectors.toMap(RoutineSlot::getId, s -> s));
        List<RoutineSlot> selected = new ArrayList<>(wanted.size());
        for (Long id : request.slotIds()) {
            RoutineSlot slot = byId.get(id);
            if (slot == null) {
                throw new BadRequestException("Slot " + id + " does not belong to the source section");
            }
            if (!selected.contains(slot)) {
                selected.add(slot);
            }
        }
        return selected;
    }

    private RoutineCopyPreview toCopyPreview(Long roomId, CopyPlan plan) {
        List<SectionRoutineSlotResponse> addResponses = plan.selectedSource().stream()
                .map(s -> {
                    List<TeacherConflict> conflicts = findTeacherConflictsForSlot(
                            null, plan.target().getId(), s.getDay(), s.getStartTime(), s.getEndTime(),
                            s.getTeacher(), plan.comparisonPool());
                    return toSlotResponse(s, null, null, conflicts);
                })
                .toList();
        List<SectionRoutineSlotResponse> replaceResponses = plan.toReplace().stream()
                .map(s -> toSlotResponse(s, null, null, List.of()))
                .toList();
        return new RoutineCopyPreview(
                plan.source().getId(),
                plan.source().getName(),
                plan.target().getId(),
                plan.target().getName(),
                addResponses,
                replaceResponses,
                plan.teacherConflicts(),
                !plan.toReplace().isEmpty());
    }

    private List<TeacherConflict> findTeacherConflictsForSlot(
            Long selfSlotId, Long sectionId, DayOfWeek day, LocalTime start, LocalTime end,
            User teacher, List<RoutineSlot> roomSlots) {
        if (teacher == null || roomSlots == null || roomSlots.isEmpty()) {
            return List.of();
        }
        List<TeacherConflict> conflicts = new ArrayList<>();
        for (RoutineSlot other : roomSlots) {
            if (other.getSection() == null || Objects.equals(other.getId(), selfSlotId)) {
                continue;
            }
            if (Objects.equals(other.getSection().getId(), sectionId)) {
                continue;
            }
            if (other.getDay() == day
                    && other.getTeacher() != null
                    && Objects.equals(other.getTeacher().getId(), teacher.getId())
                    && other.overlaps(start, end)) {
                conflicts.add(new TeacherConflict(
                        other.getId(),
                        other.getSection().getId(),
                        other.getSection().getName(),
                        teacher.getId(),
                        teacher.getName(),
                        other.getDay(),
                        other.getStartTime(),
                        other.getEndTime(),
                        other.getSubject().getCode()));
            }
        }
        return conflicts;
    }

    private SectionRoutineSlotResponse toSlotResponse(
            RoutineSlot slot, LocalDate date, RoutineException ex, List<TeacherConflict> conflicts) {
        boolean cancelled = ex != null && ex.getType() == RoutineExceptionType.CANCELLED;
        boolean rescheduled = ex != null && ex.getType() == RoutineExceptionType.RESCHEDULED;
        LocalTime effectiveStart = rescheduled ? ex.getOverrideStartTime() : slot.getStartTime();
        LocalTime effectiveEnd = rescheduled ? ex.getOverrideEndTime() : slot.getEndTime();
        String effectiveRoom = rescheduled ? ex.getOverrideRoom() : slot.getRoom();
        User effectiveTeacher = rescheduled ? ex.getOverrideTeacher() : slot.getTeacher();

        return new SectionRoutineSlotResponse(
                slot.getId(),
                slot.getSection().getId(),
                slot.getSection().getName(),
                slot.getDay(),
                date,
                effectiveStart,
                effectiveEnd,
                effectiveRoom,
                RoutineMapper.toSubjectSummary(slot.getSubject()),
                RoutineMapper.toTeacherSummary(effectiveTeacher),
                cancelled,
                ex == null ? null : toExceptionResponse(ex),
                conflicts);
    }

    private RoutineExceptionResponse toExceptionResponse(RoutineException ex) {
        return new RoutineExceptionResponse(
                ex.getId(),
                ex.getSlot().getId(),
                ex.getExceptionDate(),
                ex.getType(),
                ex.getOverrideStartTime(),
                ex.getOverrideEndTime(),
                ex.getOverrideRoom(),
                RoutineMapper.toTeacherSummary(ex.getOverrideTeacher()),
                ex.getNote());
    }

    private ClassSection resolveTargetSection(Long roomId, Long requestedSectionId, ClassroomMember actor) {
        if (requestedSectionId != null) {
            return classrooms.requireSection(roomId, requestedSectionId);
        }
        if (actor.getSection() != null) {
            return actor.getSection();
        }
        List<ClassSection> all = classrooms.listSections(roomId);
        if (all.isEmpty()) {
            throw new ResourceNotFoundException("ClassSection", roomId);
        }
        return all.get(0);
    }

    private void checkSectionOverlap(Long roomId, Long sectionId, DayOfWeek day,
                                     LocalTime start, LocalTime end, Long excludeSlotId) {
        boolean overlaps = slotRepository.findByClassroomIdAndSectionIdAndDay(roomId, sectionId, day).stream()
                .filter(existing -> !Objects.equals(existing.getId(), excludeSlotId))
                .anyMatch(existing -> existing.overlaps(start, end));
        if (overlaps) {
            throw new ConflictException("Routine slot overlaps with an existing slot in this section on " + day);
        }
    }

    private void checkDatedSectionOverlap(Long roomId, Long sectionId, LocalDate date,
                                          LocalTime start, LocalTime end, Long excludeSlotId) {
        Map<Long, RoutineException> onDate = exceptionRepository
                .findByClassroomIdAndSectionIdAndExceptionDateBetween(roomId, sectionId, date, date).stream()
                .collect(Collectors.toMap(e -> e.getSlot().getId(), e -> e));

        for (RoutineSlot existing : slotRepository.findByClassroomIdAndSectionIdAndDay(roomId, sectionId, date.getDayOfWeek())) {
            if (Objects.equals(existing.getId(), excludeSlotId)) {
                continue;
            }
            RoutineException ex = onDate.get(existing.getId());
            if (ex != null && ex.getType() == RoutineExceptionType.CANCELLED) {
                continue;
            }
            LocalTime exStart = ex != null && ex.getType() == RoutineExceptionType.RESCHEDULED
                    ? ex.getOverrideStartTime() : existing.getStartTime();
            LocalTime exEnd = ex != null && ex.getType() == RoutineExceptionType.RESCHEDULED
                    ? ex.getOverrideEndTime() : existing.getEndTime();
            if (exStart.isBefore(end) && exEnd.isAfter(start)) {
                throw new ConflictException("Rescheduled time overlaps with another slot on " + date);
            }
        }
    }

    private void invalidateCacheAfterSlotMutation(Long roomId, Long sectionId, boolean affectsTeacherConflicts) {
        if (affectsTeacherConflicts) {
            cacheProxy.invalidateRoom(roomId);
        } else {
            cacheProxy.invalidateSection(roomId, sectionId);
        }
    }

    private RoutineSlot findRoomSlot(Long roomId, Long slotId) {
        return slotRepository.findByIdAndClassroomId(slotId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("RoutineSlot", slotId));
    }

    private Subject findSubject(Long subjectId) {
        return subjectRepository.findById(subjectId)
                .orElseThrow(() -> new ResourceNotFoundException("Subject", subjectId));
    }

    private User resolveTeacher(Long roomId, Long teacherId) {
        if (teacherId == null) {
            return null;
        }
        User user = userRepository.findById(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("User", teacherId));
        if (!classrooms.isRoomTeacher(roomId, user)) {
            throw new BadRequestException("User " + teacherId + " is not an approved TEACHER in this classroom");
        }
        return user;
    }

    private static void validateTimeRange(LocalTime start, LocalTime end) {
        if (!end.isAfter(start)) {
            throw new BadRequestException("endTime must be after startTime");
        }
    }

    private static RoutineSlotRequest snapshot(RoutineSlot slot) {
        return new RoutineSlotRequest(
                slot.getDay(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getRoom(),
                slot.getSubject().getId(),
                slot.getTeacher() == null ? null : slot.getTeacher().getId());
    }

    private record CopyPlan(
            ClassSection source,
            ClassSection target,
            List<RoutineSlot> selectedSource,
            List<RoutineSlot> toReplace,
            List<TeacherConflict> teacherConflicts,
            List<RoutineSlot> comparisonPool) { }
}
