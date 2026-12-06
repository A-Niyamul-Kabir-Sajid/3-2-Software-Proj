package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.assignment.dto.SubmissionResponse;
import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.entity.Submission;
import edu.kuet.classsync.assignment.mapper.AssignmentMapper;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.assignment.state.AssignmentStateFactory;
import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.AttachmentSummary;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationService;
import edu.kuet.classsync.comment.discussion.ClassroomDiscussionService;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.common.metrics.BusinessMetrics;
import edu.kuet.classsync.form.dto.FormSubmissionResponse;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.entity.FormResponse;
import edu.kuet.classsync.form.mapper.FormMapper;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.form.repository.FormResponseRepository;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.notice.repository.NoticeRepository;
import edu.kuet.classsync.poll.ClassroomPollService;
import edu.kuet.classsync.poll.PollResponse;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.DetachAttachmentResponse;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.upload.entity.StorageType;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Classroom-scoped shared feed, personal "My teaching" workspace, notices, assignments,
 * forms, and per-student completions with strict teacher-ownership and multi-tag support.
 */
@Service
public class ClassroomCourseworkService {

    private final ClassroomService classrooms;
    private final ClassroomAuthorshipGuard ownership;
    private final ClassroomTagSupport tagSupport;
    private final PostReferenceService referenceService;
    private final PostReferenceRepository referenceRepository;
    private final NoticeRepository noticeRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final ClassFormRepository formRepository;
    private final FormResponseRepository formResponseRepository;
    private final AttachmentRepository attachmentRepository;
    private final ClassroomPollService pollService;
    private final CommentRepository commentRepository;
    private final ClassroomDiscussionService discussionService;
    private final ClassroomNotificationService notificationService;
    private final BusinessMetrics businessMetrics;

    public ClassroomCourseworkService(
            ClassroomService classrooms,
            ClassroomAuthorshipGuard ownership,
            ClassroomTagSupport tagSupport,
            PostReferenceService referenceService,
            PostReferenceRepository referenceRepository,
            NoticeRepository noticeRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            ClassFormRepository formRepository,
            FormResponseRepository formResponseRepository,
            AttachmentRepository attachmentRepository,
            ClassroomPollService pollService,
            CommentRepository commentRepository,
            ClassroomDiscussionService discussionService,
            ClassroomNotificationService notificationService,
            BusinessMetrics businessMetrics) {
        this.classrooms = classrooms;
        this.ownership = ownership;
        this.tagSupport = tagSupport;
        this.referenceService = referenceService;
        this.referenceRepository = referenceRepository;
        this.noticeRepository = noticeRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.formRepository = formRepository;
        this.formResponseRepository = formResponseRepository;
        this.attachmentRepository = attachmentRepository;
        this.pollService = pollService;
        this.commentRepository = commentRepository;
        this.discussionService = discussionService;
        this.notificationService = notificationService;
        this.businessMetrics = businessMetrics;
    }

    @Transactional(readOnly = true)
    public List<ClassroomFeedItem> getFeed(
            Long roomId, Long sectionId, Long subjectId, Boolean noSubject, FeedItemType typeFilter, String query) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Map<String, List<ResolvedReferenceResponse>> refsByKey =
                referenceService.resolveAllForRoom(roomId, viewer.getUser());
        List<ClassroomFeedItem> items = new ArrayList<>();

        if (typeFilter == null || typeFilter == FeedItemType.NOTICE) {
            List<Notice> notices = noticeRepository.findByClassroomIdOrderByPinnedDescIdDesc(roomId).stream()
                    .filter(n -> !n.isArchived())
                    .filter(n -> ClassroomTagSupport.matchesTags(n.getSections(), n.getSubjects(), sectionId, subjectId, noSubject))
                    .filter(n -> matchesQuery(q, n.getTitle(), n.getBody()))
                    .toList();
            for (Notice n : notices) {
                items.add(noticeToFeedItem(n, refsByKey.getOrDefault(
                        PostReferenceService.key(FeedItemType.NOTICE, n.getId()), List.of())));
            }
        }

        if (typeFilter == null || typeFilter == FeedItemType.ASSIGNMENT) {
            List<Assignment> visibleAssignments = assignmentRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                    .filter(a -> isAssignmentVisibleInFeed(a, viewer.getUser()))
                    .filter(a -> ClassroomTagSupport.matchesTags(a.getSections(), effectiveSubjects(a), sectionId, subjectId, noSubject))
                    .filter(a -> matchesQuery(q, a.getTitle(), a.getDescription()))
                    .toList();
            Map<Long, Boolean> completedMap = mapCompletedAssignments(visibleAssignments, viewer.getUser());
            Map<Long, Long> completedCounts = countCompletedAssignments(visibleAssignments);
            Map<Long, Long> visibleCommentCounts = countVisibleComments(roomId, visibleAssignments, viewer.getUser());
            for (Assignment a : visibleAssignments) {
                ClassroomAssignmentResponse res = toAssignmentResponse(
                        roomId, a,
                        completedMap.getOrDefault(a.getId(), false),
                        completedCounts.getOrDefault(a.getId(), 0L),
                        visibleCommentCounts.getOrDefault(a.getId(), 0L),
                        refsByKey.getOrDefault(PostReferenceService.key(FeedItemType.ASSIGNMENT, a.getId()), List.of()));
                items.add(assignmentToFeedItem(res));
            }
        }

        if (typeFilter == null || typeFilter == FeedItemType.FORM) {
            List<ClassForm> forms = formRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                    .filter(f -> !f.isArchived())
                    .filter(f -> ClassroomTagSupport.matchesTags(f.getSections(), f.getSubjects(), sectionId, subjectId, noSubject))
                    .filter(f -> matchesQuery(q, f.getTitle(), f.getDescription()))
                    .toList();
            Map<Long, Boolean> submittedMap = mapSubmittedForms(forms, viewer.getUser());
            Map<Long, Long> submittedCounts = countSubmittedForms(forms);
            for (ClassForm f : forms) {
                ClassroomFormResponse res = toFormResponse(
                        f,
                        submittedMap.getOrDefault(f.getId(), false),
                        submittedCounts.getOrDefault(f.getId(), 0L),
                        refsByKey.getOrDefault(PostReferenceService.key(FeedItemType.FORM, f.getId()), List.of()));
                items.add(formToFeedItem(res));
            }
        }

        if (typeFilter == null || typeFilter == FeedItemType.POLL) {
            List<PollResponse> polls = pollService.list(roomId, sectionId, subjectId, noSubject, false).stream()
                    .filter(p -> matchesQuery(q, p.question(), null))
                    .toList();
            for (PollResponse p : polls) {
                items.add(pollToFeedItem(p));
            }
        }

        items.sort(Comparator
                .comparing(ClassroomFeedItem::pinned).reversed()
                .thenComparing(ClassroomFeedItem::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ClassroomFeedItem::id, Comparator.reverseOrder()));
        return items;
    }

    @Transactional(readOnly = true)
    public MyTeachingResponse getMyTeaching(Long roomId) {
        ClassroomMember actor = requireStaff(roomId);
        User me = actor.getUser();
        Map<String, List<ResolvedReferenceResponse>> refsByKey =
                referenceService.resolveAllForRoom(roomId, me);

        List<Assignment> myAssignments = assignmentRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                .filter(a -> Objects.equals(a.getAuthor().getId(), me.getId()))
                .toList();
        Map<Long, Boolean> completedMap = mapCompletedAssignments(myAssignments, me);
        Map<Long, Long> completedCounts = countCompletedAssignments(myAssignments);
        Map<Long, Long> visibleCommentCounts = countVisibleComments(roomId, myAssignments, me);
        List<ClassroomAssignmentResponse> assignmentViews = myAssignments.stream()
                .map(a -> toAssignmentResponse(
                        roomId, a,
                        completedMap.getOrDefault(a.getId(), false),
                        completedCounts.getOrDefault(a.getId(), 0L),
                        visibleCommentCounts.getOrDefault(a.getId(), 0L),
                        refsByKey.getOrDefault(PostReferenceService.key(FeedItemType.ASSIGNMENT, a.getId()), List.of())))
                .toList();

        List<ClassForm> myForms = formRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                .filter(f -> Objects.equals(f.getAuthor().getId(), me.getId()))
                .toList();
        Map<Long, Boolean> submittedMap = mapSubmittedForms(myForms, me);
        Map<Long, Long> submittedCounts = countSubmittedForms(myForms);
        List<ClassroomFormResponse> formViews = myForms.stream()
                .map(f -> toFormResponse(
                        f,
                        submittedMap.getOrDefault(f.getId(), false),
                        submittedCounts.getOrDefault(f.getId(), 0L),
                        refsByKey.getOrDefault(PostReferenceService.key(FeedItemType.FORM, f.getId()), List.of())))
                .toList();

        List<ClassroomNoticeResponse> noticeViews = noticeRepository.findByClassroomIdOrderByPinnedDescIdDesc(roomId).stream()
                .filter(n -> Objects.equals(n.getAuthor().getId(), me.getId()))
                .map(n -> toNoticeResponse(n, refsByKey.getOrDefault(
                        PostReferenceService.key(FeedItemType.NOTICE, n.getId()), List.of())))
                .toList();

        List<PollResponse> pollViews = pollService.listByAuthor(roomId, actor);
        return new MyTeachingResponse(assignmentViews, formViews, noticeViews, pollViews);
    }

    // ---- Room Notices ----

    @Transactional(readOnly = true)
    public List<ClassroomNoticeResponse> listNotices(Long roomId, Long sectionId, Long subjectId, Boolean noSubject, String query) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Map<String, List<ResolvedReferenceResponse>> refsByKey =
                referenceService.resolveAllForRoom(roomId, viewer.getUser());
        return noticeRepository.findByClassroomIdOrderByPinnedDescIdDesc(roomId).stream()
                .filter(n -> !n.isArchived())
                .filter(n -> ClassroomTagSupport.matchesTags(n.getSections(), n.getSubjects(), sectionId, subjectId, noSubject))
                .filter(n -> matchesQuery(q, n.getTitle(), n.getBody()))
                .map(n -> toNoticeResponse(n, refsByKey.getOrDefault(
                        PostReferenceService.key(FeedItemType.NOTICE, n.getId()), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ClassroomNoticeResponse getNotice(Long roomId, Long noticeId) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        Notice notice = findRoomNotice(roomId, noticeId);
        if (notice.isArchived() && !Objects.equals(notice.getAuthor().getId(), viewer.getUser().getId())) {
            throw new ResourceNotFoundException("Notice", noticeId);
        }
        return toNoticeResponse(notice, referenceService.resolveForSource(roomId, FeedItemType.NOTICE, noticeId, viewer.getUser()));
    }

    @Transactional
    public ClassroomNoticeResponse createNotice(Long roomId, ClassroomNoticeRequest request) {
        ClassroomMember actor = requireStaff(roomId);
        Notice notice = new Notice(
                request.title().strip(),
                request.body() == null ? "" : request.body().strip(),
                request.pinned(),
                actor.getUser(),
                actor.getRoom());
        notice.replaceSections(tagSupport.resolveSections(roomId, request.sectionIds()));
        notice.replaceSubjects(tagSupport.resolveSubjects(request.subjectIds()));
        Notice saved = noticeRepository.saveAndFlush(notice);
        businessMetrics.noticeCreated();
        notificationService.publishIfAbsent(
                actor.getRoom(),
                null,
                actor.getUser(),
                "NOTICE_PUBLISHED",
                "New notice: " + saved.getTitle(),
                snippet(saved.getBody(), "A classroom notice was published."),
                "notice:" + saved.getId() + ":created");
        return toNoticeResponse(saved, List.of());
    }

    @Transactional
    public ClassroomNoticeResponse updateNotice(Long roomId, Long noticeId, ClassroomNoticeRequest request) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Notice notice = findRoomNotice(roomId, noticeId);
        ownership.requireCanModify(roomId, notice.getAuthor(), actor, "notice");
        if (notice.isArchived()) {
            throw new BadRequestException("Archived notice cannot be edited");
        }
        notice.setTitle(request.title().strip());
        notice.setBody(request.body() == null ? "" : request.body().strip());
        notice.setPinned(request.pinned());
        notice.replaceSections(tagSupport.resolveSections(roomId, request.sectionIds()));
        notice.replaceSubjects(tagSupport.resolveSubjects(request.subjectIds()));
        return toNoticeResponse(notice, referenceService.resolveForSource(roomId, FeedItemType.NOTICE, noticeId, actor.getUser()));
    }

    @Transactional
    public ClassroomNoticeResponse archiveNotice(Long roomId, Long noticeId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Notice notice = findRoomNotice(roomId, noticeId);
        ownership.requireCanModify(roomId, notice.getAuthor(), actor, "notice");
        notice.setArchived(true);
        return toNoticeResponse(notice, referenceService.resolveForSource(roomId, FeedItemType.NOTICE, noticeId, actor.getUser()));
    }

    @Transactional
    public void deleteNotice(Long roomId, Long noticeId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Notice notice = findRoomNotice(roomId, noticeId);
        ownership.requireCanModify(roomId, notice.getAuthor(), actor, "notice");
        referenceRepository.deleteByClassroomIdAndSourceTypeAndSourceId(roomId, FeedItemType.NOTICE, noticeId);
        referenceRepository.deleteByClassroomIdAndTargetTypeAndTargetId(roomId, FeedItemType.NOTICE, noticeId);
        noticeRepository.delete(notice);
    }

    // ---- Room Assignments ----

    @Transactional(readOnly = true)
    public List<ClassroomAssignmentResponse> listAssignments(
            Long roomId, Long sectionId, Long subjectId, Boolean noSubject, String statusFilter, String sortKey) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        String normalizedStatus = normalizeStatusFilter(statusFilter);
        List<Assignment> visible = assignmentRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                .filter(a -> isAssignmentVisibleInFeed(a, viewer.getUser()))
                .filter(a -> ClassroomTagSupport.matchesTags(a.getSections(), effectiveSubjects(a), sectionId, subjectId, noSubject))
                .toList();
        Map<Long, Boolean> completedMap = mapCompletedAssignments(visible, viewer.getUser());
        Map<Long, Long> completedCounts = countCompletedAssignments(visible);
        Map<Long, Long> visibleCommentCounts = countVisibleComments(roomId, visible, viewer.getUser());
        Map<String, List<ResolvedReferenceResponse>> refsByKey =
                referenceService.resolveAllForRoom(roomId, viewer.getUser());

        Comparator<Assignment> comparator = switch (sortKey == null ? "due" : sortKey.trim().toLowerCase(Locale.ROOT)) {
            case "newest" -> Comparator.comparing(Assignment::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(Assignment::getId, Comparator.reverseOrder());
            case "subject" -> Comparator.comparing((Assignment a) -> TagFormatter.format(a.getSections(), effectiveSubjects(a)))
                    .thenComparing(Assignment::getId, Comparator.reverseOrder());
            default -> Comparator.comparing(Assignment::getDueAt, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(Assignment::getId, Comparator.reverseOrder());
        };

        return visible.stream()
                .filter(a -> {
                    if (normalizedStatus == null) {
                        return true;
                    }
                    boolean done = completedMap.getOrDefault(a.getId(), false);
                    return "completed".equals(normalizedStatus) ? done : !done;
                })
                .sorted(comparator)
                .map(a -> toAssignmentResponse(
                        roomId, a,
                        completedMap.getOrDefault(a.getId(), false),
                        completedCounts.getOrDefault(a.getId(), 0L),
                        visibleCommentCounts.getOrDefault(a.getId(), 0L),
                        refsByKey.getOrDefault(PostReferenceService.key(FeedItemType.ASSIGNMENT, a.getId()), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ClassroomAssignmentResponse getAssignment(Long roomId, Long id) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        if (!isAssignmentVisibleToViewer(a, viewer.getUser())) {
            throw new ResourceNotFoundException("Assignment", id);
        }
        boolean completedByMe = submissionRepository.existsByAssignmentIdAndStudentId(id, viewer.getUser().getId());
        long completedCount = submissionRepository.countByAssignmentId(id);
        long visibleCommentCount = discussionService
                .countVisibleCommentsByAssignment(roomId, List.of(id), viewer.getUser().getId())
                .getOrDefault(id, 0L);
        return toAssignmentResponse(roomId, a, completedByMe, completedCount, visibleCommentCount,
                referenceService.resolveForSource(roomId, FeedItemType.ASSIGNMENT, id, viewer.getUser()));
    }

    @Transactional
    public ClassroomAssignmentResponse createAssignment(Long roomId, ClassroomAssignmentRequest request) {
        ClassroomMember actor = requireStaff(roomId);
        Set<ClassSection> sections = tagSupport.resolveSections(roomId, request.sectionIds());
        Set<Subject> subjects = tagSupport.resolveSubjects(request.subjectIds());
        Attachment attachment = resolveRoomAttachment(roomId, request.attachmentId(), null, actor);

        Assignment assignment = Assignment.builder()
                .classroom(actor.getRoom())
                .title(request.title().trim())
                .description(normalizeOptional(request.description()))
                .subject(subjects.isEmpty() ? null : subjects.iterator().next())
                .author(actor.getUser())
                .dueAt(request.dueAt())
                .link(normalizeOptional(request.link()))
                .attachment(attachment)
                .status(AssignmentStatus.DRAFT)
                .build();
        assignment.replaceSections(sections);
        assignment.replaceSubjects(subjects);
        Assignment saved = assignmentRepository.save(assignment);
        if (attachment != null) {
            attachment.assignParent("ASSIGNMENT", saved.getId());
            attachmentRepository.save(attachment);
        }
        return toAssignmentResponse(roomId, saved, false, 0, 0, List.of());
    }

    @Transactional
    public ClassroomAssignmentResponse updateAssignment(Long roomId, Long id, ClassroomAssignmentRequest request) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        ownership.requireCanModify(roomId, a.getAuthor(), actor, "assignment");
        AssignmentStateFactory.of(a.getStatus()).edit(a);

        Set<ClassSection> sections = tagSupport.resolveSections(roomId, request.sectionIds());
        Set<Subject> subjects = tagSupport.resolveSubjects(request.subjectIds());
        Attachment oldAttachment = a.getAttachment();
        Attachment attachment = resolveRoomAttachment(roomId, request.attachmentId(), id, actor);

        a.setTitle(request.title().trim());
        a.setDescription(normalizeOptional(request.description()));
        a.setDueAt(request.dueAt());
        a.setLink(normalizeOptional(request.link()));
        a.setAttachment(attachment);
        a.setSubject(subjects.isEmpty() ? null : subjects.iterator().next());
        a.replaceSections(sections);
        a.replaceSubjects(subjects);
        if (oldAttachment != null && (attachment == null || !Objects.equals(oldAttachment.getId(), attachment.getId()))) {
            oldAttachment.clearParent();
            attachmentRepository.save(oldAttachment);
        }
        if (attachment != null) {
            attachment.assignParent("ASSIGNMENT", id);
            attachmentRepository.save(attachment);
        }

        boolean completedByMe = submissionRepository.existsByAssignmentIdAndStudentId(id, actor.getUser().getId());
        long completedCount = submissionRepository.countByAssignmentId(id);
        long visibleCommentCount = discussionService
                .countVisibleCommentsByAssignment(roomId, List.of(id), actor.getUser().getId())
                .getOrDefault(id, 0L);
        return toAssignmentResponse(roomId, a, completedByMe, completedCount, visibleCommentCount,
                referenceService.resolveForSource(roomId, FeedItemType.ASSIGNMENT, id, actor.getUser()));
    }

    @Transactional
    public ClassroomAssignmentResponse patchAssignmentLinkAndDueAt(
            Long roomId, Long id, String newLink, boolean updateLink, Instant newDueAt, boolean updateDueAt) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        ownership.requireCanModify(roomId, a.getAuthor(), actor, "assignment");
        AssignmentStateFactory.of(a.getStatus()).edit(a);

        if (updateLink) {
            a.setLink(normalizeOptional(newLink));
        }
        if (updateDueAt) {
            a.setDueAt(newDueAt);
        }
        Assignment saved = assignmentRepository.saveAndFlush(a);
        boolean completedByMe = submissionRepository.existsByAssignmentIdAndStudentId(id, actor.getUser().getId());
        long completedCount = submissionRepository.countByAssignmentId(id);
        long visibleCommentCount = discussionService
                .countVisibleCommentsByAssignment(roomId, List.of(id), actor.getUser().getId())
                .getOrDefault(id, 0L);
        return toAssignmentResponse(roomId, saved, completedByMe, completedCount, visibleCommentCount,
                referenceService.resolveForSource(roomId, FeedItemType.ASSIGNMENT, id, actor.getUser()));
    }

    @Transactional
    public ClassroomAssignmentResponse publishAssignment(Long roomId, Long id) {
        return transitionAssignmentState(roomId, id, AssignmentStatus.PUBLISHED);
    }

    @Transactional
    public ClassroomAssignmentResponse closeAssignment(Long roomId, Long id) {
        return transitionAssignmentState(roomId, id, AssignmentStatus.CLOSED);
    }

    @Transactional
    public ClassroomAssignmentResponse archiveAssignment(Long roomId, Long id) {
        return transitionAssignmentState(roomId, id, AssignmentStatus.ARCHIVED);
    }

    private ClassroomAssignmentResponse transitionAssignmentState(Long roomId, Long id, AssignmentStatus target) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        ownership.requireCanModify(roomId, a.getAuthor(), actor, "assignment");
        if (target == AssignmentStatus.PUBLISHED) {
            AssignmentStateFactory.of(a.getStatus()).publish(a);
            notificationService.publishIfAbsent(
                    actor.getRoom(),
                    null,
                    actor.getUser(),
                    "ASSIGNMENT_PUBLISHED",
                    "Assignment published: " + a.getTitle(),
                    snippet(a.getDescription(), "An assignment was published."),
                    "assignment:" + a.getId() + ":published");
        } else if (target == AssignmentStatus.CLOSED) {
            AssignmentStateFactory.of(a.getStatus()).close(a);
        } else if (target == AssignmentStatus.ARCHIVED) {
            a.setStatus(AssignmentStatus.ARCHIVED);
        }
        boolean completedByMe = submissionRepository.existsByAssignmentIdAndStudentId(id, actor.getUser().getId());
        long completedCount = submissionRepository.countByAssignmentId(id);
        long visibleCommentCount = discussionService
                .countVisibleCommentsByAssignment(roomId, List.of(id), actor.getUser().getId())
                .getOrDefault(id, 0L);
        return toAssignmentResponse(roomId, a, completedByMe, completedCount, visibleCommentCount,
                referenceService.resolveForSource(roomId, FeedItemType.ASSIGNMENT, id, actor.getUser()));
    }

    @Transactional
    public void deleteAssignment(Long roomId, Long id) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        ownership.requireCanModify(roomId, a.getAuthor(), actor, "assignment");
        referenceRepository.deleteByClassroomIdAndSourceTypeAndSourceId(roomId, FeedItemType.ASSIGNMENT, id);
        referenceRepository.deleteByClassroomIdAndTargetTypeAndTargetId(roomId, FeedItemType.ASSIGNMENT, id);
        commentRepository.clearParentsByAssignmentId(id);
        commentRepository.deleteByAssignmentId(id);
        submissionRepository.deleteByAssignmentId(id);
        if (a.getAttachment() != null) {
            Attachment oldAtt = a.getAttachment();
            oldAtt.clearParent();
            attachmentRepository.save(oldAtt);
        }
        assignmentRepository.delete(a);
    }

    @Transactional
    public DetachAttachmentResponse detachAssignmentAttachment(Long roomId, Long id) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        ownership.requireCanModify(roomId, a.getAuthor(), actor, "assignment");
        AssignmentStateFactory.of(a.getStatus()).edit(a);

        Attachment att = a.getAttachment();
        if (att == null) {
            throw new BadRequestException("Assignment has no attachment to detach");
        }
        a.setAttachment(null);
        att.clearParent();
        assignmentRepository.saveAndFlush(a);
        attachmentRepository.saveAndFlush(att);

        String explanation = att.getStorageType() == StorageType.GOOGLE_DRIVE
                ? "Detached attachment from the assignment in ClassSync. The underlying Google Drive file (ID "
                        + att.getProviderFileId() + ") was NOT deleted; any direct Google Drive sharing remains managed in Google Drive."
                : "Detached attachment from the assignment in ClassSync. The stored file remains available in classroom files.";
        return new DetachAttachmentResponse(
                a.getId(),
                att.getId(),
                att.getStorageType(),
                att.getProviderFileId(),
                att.getProviderFolderId(),
                false,
                explanation);
    }

    @Transactional
    public ClassroomAssignmentResponse reattachAssignmentAttachment(Long roomId, Long id, Long attachmentId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        ownership.requireCanModify(roomId, a.getAuthor(), actor, "assignment");
        AssignmentStateFactory.of(a.getStatus()).edit(a);

        Attachment att = resolveRoomAttachment(roomId, attachmentId, id, actor);
        a.setAttachment(att);
        att.assignParent("ASSIGNMENT", a.getId());
        assignmentRepository.saveAndFlush(a);
        attachmentRepository.saveAndFlush(att);

        boolean completedByMe = submissionRepository.existsByAssignmentIdAndStudentId(id, actor.getUser().getId());
        long completedCount = submissionRepository.countByAssignmentId(id);
        long visibleCommentCount = discussionService
                .countVisibleCommentsByAssignment(roomId, List.of(id), actor.getUser().getId())
                .getOrDefault(id, 0L);
        return toAssignmentResponse(roomId, a, completedByMe, completedCount, visibleCommentCount,
                referenceService.resolveForSource(roomId, FeedItemType.ASSIGNMENT, id, actor.getUser()));
    }

    @Transactional
    public SubmissionResponse completeAssignment(Long roomId, Long id) {
        ClassroomMember learner = requireStudentOrCr(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        if (!AssignmentStateFactory.of(a.getStatus()).visibleToStudents()) {
            throw new ResourceNotFoundException("Assignment", id);
        }
        if (a.getStatus() != AssignmentStatus.PUBLISHED) {
            throw new BadRequestException("Closed assignments cannot be completed");
        }
        if (submissionRepository.existsByAssignmentIdAndStudentId(id, learner.getUser().getId())) {
            throw new ConflictException("Assignment already marked complete");
        }
        Submission saved = submissionRepository.save(new Submission(a, learner.getUser(), Instant.now()));
        businessMetrics.assignmentCompleted();
        return AssignmentMapper.toSubmissionResponse(saved);
    }

    @Transactional
    public void uncompleteAssignment(Long roomId, Long id) {
        ClassroomMember learner = requireStudentOrCr(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        if (!AssignmentStateFactory.of(a.getStatus()).visibleToStudents()) {
            throw new ResourceNotFoundException("Assignment", id);
        }
        if (a.getStatus() != AssignmentStatus.PUBLISHED) {
            throw new BadRequestException("Closed assignments cannot be reopened");
        }
        Submission submission = submissionRepository.findByAssignmentIdAndStudentId(id, learner.getUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Submission", id));
        submissionRepository.delete(submission);
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponse> listAssignmentSubmissions(Long roomId, Long id) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Assignment a = findRoomAssignment(roomId, id);
        ownership.requireCanInspectResponses(roomId, a.getAuthor(), actor, "assignment submissions");
        return submissionRepository.findByAssignmentIdOrderByCompletedAtAsc(id).stream()
                .map(AssignmentMapper::toSubmissionResponse)
                .toList();
    }

    // ---- Room Forms ----

    @Transactional(readOnly = true)
    public List<ClassroomFormResponse> listForms(
            Long roomId, Long sectionId, Long subjectId, Boolean noSubject, String statusFilter) {
        return listForms(roomId, sectionId, subjectId, noSubject, statusFilter, null);
    }

    @Transactional(readOnly = true)
    public List<ClassroomFormResponse> listForms(
            Long roomId, Long sectionId, Long subjectId, Boolean noSubject, String statusFilter, String sortKey) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        String normalizedStatus = normalizeStatusFilter(statusFilter);
        List<ClassForm> visible = formRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                .filter(f -> !f.isArchived())
                .filter(f -> ClassroomTagSupport.matchesTags(f.getSections(), f.getSubjects(), sectionId, subjectId, noSubject))
                .toList();
        Map<Long, Boolean> submittedMap = mapSubmittedForms(visible, viewer.getUser());
        Map<Long, Long> submittedCounts = countSubmittedForms(visible);
        Map<String, List<ResolvedReferenceResponse>> refsByKey =
                referenceService.resolveAllForRoom(roomId, viewer.getUser());

        Comparator<ClassForm> comparator = switch (sortKey == null ? "newest" : sortKey.trim().toLowerCase(Locale.ROOT)) {
            case "deadline", "due" -> Comparator.comparing(ClassForm::getDeadline, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(ClassForm::getId, Comparator.reverseOrder());
            default -> Comparator.comparing(ClassForm::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(ClassForm::getId, Comparator.reverseOrder());
        };

        return visible.stream()
                .filter(f -> {
                    if (normalizedStatus == null) {
                        return true;
                    }
                    boolean done = submittedMap.getOrDefault(f.getId(), false);
                    return "completed".equals(normalizedStatus) ? done : !done;
                })
                .sorted(comparator)
                .map(f -> toFormResponse(
                        f,
                        submittedMap.getOrDefault(f.getId(), false),
                        submittedCounts.getOrDefault(f.getId(), 0L),
                        refsByKey.getOrDefault(PostReferenceService.key(FeedItemType.FORM, f.getId()), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ClassroomFormResponse getForm(Long roomId, Long id) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        ClassForm form = findRoomForm(roomId, id);
        if (form.isArchived() && !Objects.equals(form.getAuthor().getId(), viewer.getUser().getId())) {
            throw new ResourceNotFoundException("ClassForm", id);
        }
        boolean submittedByMe = formResponseRepository.existsByFormIdAndStudentId(id, viewer.getUser().getId());
        long submittedCount = formResponseRepository.countByFormId(id);
        return toFormResponse(form, submittedByMe, submittedCount,
                referenceService.resolveForSource(roomId, FeedItemType.FORM, id, viewer.getUser()));
    }

    @Transactional
    public ClassroomFormResponse createForm(Long roomId, ClassroomFormRequest request) {
        ClassroomMember actor = requireStaff(roomId);
        ClassForm form = new ClassForm(
                actor.getRoom(),
                request.title().trim(),
                normalizeOptional(request.description()),
                request.url().trim(),
                request.deadline(),
                actor.getUser());
        form.replaceSections(tagSupport.resolveSections(roomId, request.sectionIds()));
        form.replaceSubjects(tagSupport.resolveSubjects(request.subjectIds()));
        ClassForm saved = formRepository.saveAndFlush(form);
        notificationService.publishIfAbsent(
                actor.getRoom(),
                null,
                actor.getUser(),
                "FORM_PUBLISHED",
                "New form: " + saved.getTitle(),
                snippet(saved.getDescription(), "A classroom form was published."),
                "form:" + saved.getId() + ":created");
        return toFormResponse(saved, false, 0, List.of());
    }

    @Transactional
    public ClassroomFormResponse updateForm(Long roomId, Long id, ClassroomFormRequest request) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        ClassForm form = findRoomForm(roomId, id);
        ownership.requireCanModify(roomId, form.getAuthor(), actor, "form");
        if (form.isArchived()) {
            throw new BadRequestException("Archived form cannot be edited");
        }
        form.setTitle(request.title().trim());
        form.setDescription(normalizeOptional(request.description()));
        form.setUrl(request.url().trim());
        form.setDeadline(request.deadline());
        form.replaceSections(tagSupport.resolveSections(roomId, request.sectionIds()));
        form.replaceSubjects(tagSupport.resolveSubjects(request.subjectIds()));

        boolean submittedByMe = formResponseRepository.existsByFormIdAndStudentId(id, actor.getUser().getId());
        long submittedCount = formResponseRepository.countByFormId(id);
        return toFormResponse(form, submittedByMe, submittedCount,
                referenceService.resolveForSource(roomId, FeedItemType.FORM, id, actor.getUser()));
    }

    @Transactional
    public ClassroomFormResponse patchFormUrlAndDeadline(
            Long roomId, Long id, String newUrl, boolean updateUrl, Instant newDeadline, boolean updateDeadline) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        ClassForm form = findRoomForm(roomId, id);
        ownership.requireCanModify(roomId, form.getAuthor(), actor, "form");
        if (form.isArchived()) {
            throw new ConflictException("Archived form cannot be edited");
        }
        if (updateUrl) {
            String normalized = normalizeOptional(newUrl);
            if (normalized == null) {
                throw new BadRequestException("Form URL cannot be blank");
            }
            form.setUrl(normalized);
        }
        if (updateDeadline) {
            form.setDeadline(newDeadline);
        }
        ClassForm saved = formRepository.saveAndFlush(form);
        boolean submittedByMe = formResponseRepository.existsByFormIdAndStudentId(id, actor.getUser().getId());
        long submittedCount = formResponseRepository.countByFormId(id);
        return toFormResponse(saved, submittedByMe, submittedCount,
                referenceService.resolveForSource(roomId, FeedItemType.FORM, id, actor.getUser()));
    }

    @Transactional
    public ClassroomFormResponse archiveForm(Long roomId, Long id) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        ClassForm form = findRoomForm(roomId, id);
        ownership.requireCanModify(roomId, form.getAuthor(), actor, "form");
        form.setArchived(true);
        boolean submittedByMe = formResponseRepository.existsByFormIdAndStudentId(id, actor.getUser().getId());
        long submittedCount = formResponseRepository.countByFormId(id);
        return toFormResponse(form, submittedByMe, submittedCount,
                referenceService.resolveForSource(roomId, FeedItemType.FORM, id, actor.getUser()));
    }

    @Transactional
    public void deleteForm(Long roomId, Long id) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        ClassForm form = findRoomForm(roomId, id);
        ownership.requireCanModify(roomId, form.getAuthor(), actor, "form");
        referenceRepository.deleteByClassroomIdAndSourceTypeAndSourceId(roomId, FeedItemType.FORM, id);
        referenceRepository.deleteByClassroomIdAndTargetTypeAndTargetId(roomId, FeedItemType.FORM, id);
        formResponseRepository.deleteByFormId(id);
        formRepository.delete(form);
    }

    @Transactional
    public FormSubmissionResponse submitForm(Long roomId, Long id) {
        ClassroomMember learner = requireStudentOrCr(roomId);
        ClassForm form = findRoomForm(roomId, id);
        if (form.isArchived()) {
            throw new ResourceNotFoundException("ClassForm", id);
        }
        if (form.getDeadline() != null && Instant.now().isAfter(form.getDeadline())) {
            throw new BadRequestException("Form deadline has passed");
        }
        if (formResponseRepository.existsByFormIdAndStudentId(id, learner.getUser().getId())) {
            throw new ConflictException("Form already submitted");
        }
        FormResponse saved = formResponseRepository.save(new FormResponse(form, learner.getUser(), Instant.now()));
        return FormMapper.toSubmissionResponse(saved);
    }

    @Transactional
    public void unsubmitForm(Long roomId, Long id) {
        ClassroomMember learner = requireStudentOrCr(roomId);
        ClassForm form = findRoomForm(roomId, id);
        if (form.isArchived()) {
            throw new ResourceNotFoundException("ClassForm", id);
        }
        if (form.getDeadline() != null && Instant.now().isAfter(form.getDeadline())) {
            throw new BadRequestException("Form deadline has passed");
        }
        FormResponse existing = formResponseRepository.findByFormIdAndStudentId(id, learner.getUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("FormResponse", id));
        formResponseRepository.delete(existing);
    }

    @Transactional(readOnly = true)
    public List<FormSubmissionResponse> listFormResponses(Long roomId, Long id) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        ClassForm form = findRoomForm(roomId, id);
        ownership.requireCanInspectResponses(roomId, form.getAuthor(), actor, "form responses");
        return formResponseRepository.findByFormIdOrderBySubmittedAtAsc(id).stream()
                .map(FormMapper::toSubmissionResponse)
                .toList();
    }

    // ---- Internal Helpers ----

    private ClassroomMember requireStaff(Long roomId) {
        ClassroomMember member = classrooms.requireMember(roomId);
        if (member.getRole() != RoleName.CR && member.getRole() != RoleName.TEACHER) {
            throw new ForbiddenOperationException("Classroom staff required");
        }
        return member;
    }

    private ClassroomMember requireStudentOrCr(Long roomId) {
        ClassroomMember member = classrooms.requireMember(roomId);
        if (member.getRole() != RoleName.STUDENT && member.getRole() != RoleName.CR) {
            throw new ForbiddenOperationException("Classroom student or CR role required");
        }
        return member;
    }

    private Notice findRoomNotice(Long roomId, Long noticeId) {
        return noticeRepository.findByIdAndClassroomId(noticeId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Notice", noticeId));
    }

    private Assignment findRoomAssignment(Long roomId, Long id) {
        return assignmentRepository.findByIdAndClassroomId(id, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment", id));
    }

    private ClassForm findRoomForm(Long roomId, Long id) {
        return formRepository.findByIdAndClassroomId(id, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("ClassForm", id));
    }

    private Attachment resolveRoomAttachment(Long roomId, Long attachmentId, Long currentAssignmentId, ClassroomMember actor) {
        if (attachmentId == null) {
            return null;
        }
        Attachment attachment = attachmentRepository.findByIdAndClassroomId(attachmentId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", attachmentId));
        if (!Objects.equals(attachment.getUploadedBy().getId(), actor.getUser().getId())
                && ownership.isTeacherAuthor(roomId, attachment.getUploadedBy())) {
            throw new ForbiddenOperationException("Cannot attach another teacher's uploaded file");
        }
        boolean inUse = currentAssignmentId == null
                ? assignmentRepository.existsByAttachmentId(attachmentId)
                : assignmentRepository.existsByAttachmentIdAndIdNot(attachmentId, currentAssignmentId);
        if (inUse) {
            throw new ConflictException("Attachment " + attachmentId + " is already attached to another assignment");
        }
        return attachment;
    }

    private static Set<Subject> effectiveSubjects(Assignment a) {
        if (!a.getSubjects().isEmpty()) {
            return a.getSubjects();
        }
        return a.getSubject() == null ? Set.of() : Set.of(a.getSubject());
    }

    private static boolean isAssignmentVisibleInFeed(Assignment a, User viewer) {
        if (a.getStatus() == AssignmentStatus.ARCHIVED) {
            return false;
        }
        if (a.getStatus() == AssignmentStatus.PUBLISHED || a.getStatus() == AssignmentStatus.CLOSED) {
            return true;
        }
        return Objects.equals(a.getAuthor().getId(), viewer.getId());
    }

    private static boolean isAssignmentVisibleToViewer(Assignment a, User viewer) {
        if (Objects.equals(a.getAuthor().getId(), viewer.getId())) {
            return true;
        }
        return AssignmentStateFactory.of(a.getStatus()).visibleToStudents();
    }

    private Map<Long, Boolean> mapCompletedAssignments(List<Assignment> list, User viewer) {
        List<Long> ids = list.stream().map(Assignment::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Set<Long> completed = submissionRepository.findCompletedAssignmentIds(viewer.getId(), ids);
        Map<Long, Boolean> map = new HashMap<>();
        for (Long id : ids) {
            map.put(id, completed.contains(id));
        }
        return map;
    }

    private Map<Long, Long> countCompletedAssignments(List<Assignment> list) {
        List<Long> ids = list.stream().map(Assignment::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : submissionRepository.countGroupedByAssignmentId(ids)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    private Map<Long, Boolean> mapSubmittedForms(List<ClassForm> list, User viewer) {
        List<Long> ids = list.stream().map(ClassForm::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Set<Long> submitted = formResponseRepository.findSubmittedFormIds(viewer.getId(), ids);
        Map<Long, Boolean> map = new HashMap<>();
        for (Long id : ids) {
            map.put(id, submitted.contains(id));
        }
        return map;
    }

    private Map<Long, Long> countSubmittedForms(List<ClassForm> list) {
        List<Long> ids = list.stream().map(ClassForm::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : formResponseRepository.countGroupedByFormId(ids)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    private ClassroomNoticeResponse toNoticeResponse(Notice n, List<ResolvedReferenceResponse> refs) {
        return new ClassroomNoticeResponse(
                n.getId(),
                n.getTitle(),
                n.getBody(),
                n.isPinned(),
                n.isArchived(),
                ClassroomTagSupport.toAuthor(n.getAuthor()),
                ClassroomTagSupport.toSectionTags(n.getSections()),
                ClassroomTagSupport.toSubjectTags(n.getSubjects()),
                TagFormatter.format(n.getSections(), n.getSubjects()),
                refs,
                n.getCreatedAt(),
                n.getUpdatedAt());
    }

    private Map<Long, Long> countVisibleComments(Long roomId, List<Assignment> list, User viewer) {
        List<Long> ids = list.stream().map(Assignment::getId).toList();
        return discussionService.countVisibleCommentsByAssignment(roomId, ids, viewer.getId());
    }

    private ClassroomAssignmentResponse toAssignmentResponse(
            Long roomId, Assignment a, boolean completedByMe, long completedCount, long visibleCommentCount,
            List<ResolvedReferenceResponse> refs) {
        Set<Subject> subj = effectiveSubjects(a);
        Attachment att = a.getAttachment();
        AttachmentSummary attView = att == null ? null : new AttachmentSummary(
                att.getId(), att.getOriginalName(), "/api/v1/classrooms/" + roomId + "/files/" + att.getId());
        return new ClassroomAssignmentResponse(
                a.getId(),
                a.getTitle(),
                a.getDescription(),
                ClassroomTagSupport.toAuthor(a.getAuthor()),
                a.getDueAt(),
                a.getLink(),
                attView,
                a.getStatus(),
                completedByMe,
                completedCount,
                visibleCommentCount,
                ClassroomTagSupport.toSectionTags(a.getSections()),
                ClassroomTagSupport.toSubjectTags(subj),
                TagFormatter.format(a.getSections(), subj),
                refs,
                a.getCreatedAt());
    }

    private ClassroomFormResponse toFormResponse(
            ClassForm f, boolean submittedByMe, long submittedCount, List<ResolvedReferenceResponse> refs) {
        return new ClassroomFormResponse(
                f.getId(),
                f.getTitle(),
                f.getDescription(),
                f.getUrl(),
                f.getDeadline(),
                f.isArchived(),
                ClassroomTagSupport.toAuthor(f.getAuthor()),
                submittedByMe,
                submittedCount,
                ClassroomTagSupport.toSectionTags(f.getSections()),
                ClassroomTagSupport.toSubjectTags(f.getSubjects()),
                TagFormatter.format(f.getSections(), f.getSubjects()),
                refs,
                f.getCreatedAt());
    }

    private static ClassroomFeedItem noticeToFeedItem(Notice n, List<ResolvedReferenceResponse> refs) {
        return new ClassroomFeedItem(
                FeedItemType.NOTICE,
                n.getId(),
                n.getTitle(),
                n.getBody(),
                n.isArchived() ? "ARCHIVED" : (n.isPinned() ? "PINNED" : "PUBLISHED"),
                n.isPinned(),
                n.isArchived(),
                ClassroomTagSupport.toAuthor(n.getAuthor()),
                null,
                n.getCreatedAt(),
                null,
                null,
                false,
                0L,
                0L,
                ClassroomTagSupport.toSectionTags(n.getSections()),
                ClassroomTagSupport.toSubjectTags(n.getSubjects()),
                TagFormatter.format(n.getSections(), n.getSubjects()),
                refs,
                null);
    }

    private static ClassroomFeedItem assignmentToFeedItem(ClassroomAssignmentResponse a) {
        return new ClassroomFeedItem(
                FeedItemType.ASSIGNMENT,
                a.id(),
                a.title(),
                a.description(),
                a.status().name(),
                false,
                a.status() == AssignmentStatus.ARCHIVED,
                a.author(),
                a.dueAt(),
                a.createdAt(),
                a.link(),
                a.attachment(),
                a.completedByMe(),
                a.completedCount(),
                a.visibleCommentCount(),
                a.sections(),
                a.subjects(),
                a.tagDisplay(),
                a.references(),
                null);
    }

    private static ClassroomFeedItem formToFeedItem(ClassroomFormResponse f) {
        return new ClassroomFeedItem(
                FeedItemType.FORM,
                f.id(),
                f.title(),
                f.description(),
                f.archived() ? "ARCHIVED" : "OPEN",
                false,
                f.archived(),
                f.author(),
                f.deadline(),
                f.createdAt(),
                f.url(),
                null,
                f.submittedByMe(),
                f.submittedCount(),
                0L,
                f.sections(),
                f.subjects(),
                f.tagDisplay(),
                f.references(),
                null);
    }

    private static ClassroomFeedItem pollToFeedItem(PollResponse p) {
        return new ClassroomFeedItem(
                FeedItemType.POLL,
                p.id(),
                p.question(),
                null,
                p.status().name(),
                false,
                false,
                p.author(),
                null,
                p.createdAt(),
                null,
                null,
                p.hasVoted(),
                p.totalVotes() == null ? 0L : p.totalVotes(),
                0L,
                p.sections(),
                p.subjects(),
                p.tagDisplay(),
                p.references(),
                p);
    }

    private static boolean matchesQuery(String q, String title, String body) {
        if (q.isEmpty()) {
            return true;
        }
        return (title != null && title.toLowerCase(Locale.ROOT).contains(q))
                || (body != null && body.toLowerCase(Locale.ROOT).contains(q));
    }

    private static String normalizeStatusFilter(String statusFilter) {
        if (statusFilter == null || statusFilter.isBlank()) {
            return null;
        }
        String normalized = statusFilter.trim().toLowerCase(Locale.ROOT);
        if (!"pending".equals(normalized) && !"completed".equals(normalized)) {
            throw new BadRequestException("status must be 'pending' or 'completed'");
        }
        return normalized;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String snippet(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String clean = raw.replaceAll("\\s+", " ").trim();
        return clean.length() <= 160 ? clean : clean.substring(0, 157) + "...";
    }
}
