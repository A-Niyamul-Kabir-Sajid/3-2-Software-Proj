package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.poll.Poll;
import edu.kuet.classsync.poll.PollRepository;
import edu.kuet.classsync.poll.PollStatus;
import edu.kuet.classsync.user.entity.User;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages typed directional references between posts in a classroom with target visibility enforcement. */
@Service
public class PostReferenceService {

    private final ClassroomService classrooms;
    private final ClassroomAuthorshipGuard ownership;
    private final PostReferenceRepository referenceRepository;
    private final NoticeRepository noticeRepository;
    private final AssignmentRepository assignmentRepository;
    private final ClassFormRepository formRepository;
    private final PollRepository pollRepository;

    public PostReferenceService(
            ClassroomService classrooms,
            ClassroomAuthorshipGuard ownership,
            PostReferenceRepository referenceRepository,
            NoticeRepository noticeRepository,
            AssignmentRepository assignmentRepository,
            ClassFormRepository formRepository,
            PollRepository pollRepository) {
        this.classrooms = classrooms;
        this.ownership = ownership;
        this.referenceRepository = referenceRepository;
        this.noticeRepository = noticeRepository;
        this.assignmentRepository = assignmentRepository;
        this.formRepository = formRepository;
        this.pollRepository = pollRepository;
    }

    @Transactional
    public ResolvedReferenceResponse create(Long roomId, PostReferenceRequest request) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        if (request.sourceType() == request.targetType()
                && Objects.equals(request.sourceId(), request.targetId())) {
            throw new BadRequestException("A post cannot link to itself");
        }

        User sourceAuthor = findSourceAuthor(roomId, request.sourceType(), request.sourceId());
        ownership.requireCanModify(roomId, sourceAuthor, actor, "post link");

        ResolvedReferenceResponse targetCheck = resolveTarget(roomId, request.targetType(), request.targetId(), actor.getUser());
        if (!targetCheck.accessible()) {
            throw new ResourceNotFoundException("Target " + request.targetType().name().toLowerCase(), request.targetId());
        }

        if (referenceRepository.existsByClassroomIdAndSourceTypeAndSourceIdAndTargetTypeAndTargetId(
                roomId, request.sourceType(), request.sourceId(), request.targetType(), request.targetId())) {
            throw new ConflictException("Reference already exists");
        }

        PostReference saved = referenceRepository.save(new PostReference(
                actor.getRoom(),
                request.sourceType(),
                request.sourceId(),
                request.targetType(),
                request.targetId(),
                actor.getUser()));

        return new ResolvedReferenceResponse(
                saved.getId(),
                saved.getTargetType(),
                saved.getTargetId(),
                true,
                targetCheck.targetTitle(),
                null);
    }

    @Transactional
    public void delete(Long roomId, Long refId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        PostReference ref = referenceRepository.findByIdAndClassroomId(refId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("PostReference", refId));
        User sourceAuthor = findSourceAuthor(roomId, ref.getSourceType(), ref.getSourceId());
        ownership.requireCanModify(roomId, sourceAuthor, actor, "post link");
        referenceRepository.delete(ref);
    }

    @Transactional(readOnly = true)
    public List<ResolvedReferenceResponse> resolveForSource(Long roomId, FeedItemType sourceType, Long sourceId, User viewer) {
        List<PostReference> refs = referenceRepository.findByClassroomIdAndSourceTypeAndSourceIdOrderByIdAsc(
                roomId, sourceType, sourceId);
        return refs.stream()
                .map(ref -> {
                    ResolvedReferenceResponse resolved = resolveTarget(roomId, ref.getTargetType(), ref.getTargetId(), viewer);
                    return new ResolvedReferenceResponse(
                            ref.getId(),
                            ref.getTargetType(),
                            ref.getTargetId(),
                            resolved.accessible(),
                            resolved.targetTitle(),
                            resolved.unavailableReason());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, List<ResolvedReferenceResponse>> resolveAllForRoom(Long roomId, User viewer) {
        List<PostReference> refs = referenceRepository.findByClassroomIdOrderByIdAsc(roomId);
        Map<String, List<ResolvedReferenceResponse>> grouped = new HashMap<>();
        for (PostReference ref : refs) {
            ResolvedReferenceResponse target = resolveTarget(roomId, ref.getTargetType(), ref.getTargetId(), viewer);
            ResolvedReferenceResponse item = new ResolvedReferenceResponse(
                    ref.getId(),
                    ref.getTargetType(),
                    ref.getTargetId(),
                    target.accessible(),
                    target.targetTitle(),
                    target.unavailableReason());
            grouped.computeIfAbsent(key(ref.getSourceType(), ref.getSourceId()), k -> new ArrayList<>()).add(item);
        }
        return grouped;
    }

    public static String key(FeedItemType type, Long id) {
        return type.name() + ":" + id;
    }

    private User findSourceAuthor(Long roomId, FeedItemType type, Long id) {
        return switch (type) {
            case NOTICE -> noticeRepository.findByIdAndClassroomId(id, roomId)
                    .orElseThrow(() -> new ResourceNotFoundException("Notice", id)).getAuthor();
            case ASSIGNMENT -> assignmentRepository.findByIdAndClassroomId(id, roomId)
                    .orElseThrow(() -> new ResourceNotFoundException("Assignment", id)).getAuthor();
            case FORM -> formRepository.findByIdAndClassroomId(id, roomId)
                    .orElseThrow(() -> new ResourceNotFoundException("ClassForm", id)).getAuthor();
            case POLL -> pollRepository.findByIdAndClassroomId(id, roomId)
                    .orElseThrow(() -> new ResourceNotFoundException("Poll", id)).getAuthor();
        };
    }

    private ResolvedReferenceResponse resolveTarget(Long roomId, FeedItemType targetType, Long targetId, User viewer) {
        return switch (targetType) {
            case NOTICE -> noticeRepository.findByIdAndClassroomId(targetId, roomId)
                    .filter(n -> !n.isArchived())
                    .map(n -> accessible(targetType, targetId, n.getTitle()))
                    .orElseGet(() -> unavailable(targetType, targetId));
            case ASSIGNMENT -> assignmentRepository.findByIdAndClassroomId(targetId, roomId)
                    .filter(a -> isAssignmentTargetVisible(a, viewer))
                    .map(a -> accessible(targetType, targetId, a.getTitle()))
                    .orElseGet(() -> unavailable(targetType, targetId));
            case FORM -> formRepository.findByIdAndClassroomId(targetId, roomId)
                    .filter(f -> !f.isArchived())
                    .map(f -> accessible(targetType, targetId, f.getTitle()))
                    .orElseGet(() -> unavailable(targetType, targetId));
            case POLL -> pollRepository.findByIdAndClassroomId(targetId, roomId)
                    .filter(p -> p.getStatus() != PollStatus.ARCHIVED)
                    .map(p -> accessible(targetType, targetId, p.getQuestion()))
                    .orElseGet(() -> unavailable(targetType, targetId));
        };
    }

    private static boolean isAssignmentTargetVisible(Assignment a, User viewer) {
        if (a.getStatus() == AssignmentStatus.PUBLISHED || a.getStatus() == AssignmentStatus.CLOSED) {
            return true;
        }
        return a.getStatus() == AssignmentStatus.DRAFT && Objects.equals(a.getAuthor().getId(), viewer.getId());
    }

    private static ResolvedReferenceResponse accessible(FeedItemType type, Long id, String title) {
        return new ResolvedReferenceResponse(null, type, id, true, title, null);
    }

    private static ResolvedReferenceResponse unavailable(FeedItemType type, Long id) {
        return new ResolvedReferenceResponse(null, type, id, false, null, "Archived or unavailable");
    }
}
