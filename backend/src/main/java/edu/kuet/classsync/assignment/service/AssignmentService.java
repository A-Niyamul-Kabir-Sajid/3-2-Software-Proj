package edu.kuet.classsync.assignment.service;

import edu.kuet.classsync.assignment.dto.AssignmentRequest;
import edu.kuet.classsync.assignment.dto.AssignmentResponse;
import edu.kuet.classsync.assignment.dto.SubmissionResponse;
import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.entity.Submission;
import edu.kuet.classsync.assignment.mapper.AssignmentMapper;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.assignment.state.AssignmentStateFactory;
import edu.kuet.classsync.assignment.strategy.AssignmentSortRegistry;
import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.common.dto.PageResponse;
import edu.kuet.classsync.common.event.ContentPublishedEvent;
import edu.kuet.classsync.common.event.ContentPublishedEvent.ContentType;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Assignment lifecycle CRUD, State transitions, sort strategies, and per-student completions. */
@Service
public class AssignmentService {

    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final CommentRepository commentRepository;
    private final SubjectRepository subjectRepository;
    private final AttachmentRepository attachmentRepository;
    private final CurrentUserProvider currentUser;
    private final AssignmentSortRegistry sortRegistry;
    private final ApplicationEventPublisher eventPublisher;

    public AssignmentService(AssignmentRepository assignmentRepository,
                             SubmissionRepository submissionRepository,
                             CommentRepository commentRepository,
                             SubjectRepository subjectRepository,
                             AttachmentRepository attachmentRepository,
                             CurrentUserProvider currentUser,
                             AssignmentSortRegistry sortRegistry,
                             ApplicationEventPublisher eventPublisher) {
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.commentRepository = commentRepository;
        this.subjectRepository = subjectRepository;
        this.attachmentRepository = attachmentRepository;
        this.currentUser = currentUser;
        this.sortRegistry = sortRegistry;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<AssignmentResponse> list(Long subjectId, String statusFilter, String sortKey, Pageable pageable) {
        User actor = currentUser.get();
        String normalizedFilter = normalizeStatusFilter(statusFilter);
        Specification<Assignment> spec = buildSpec(subjectId, normalizedFilter, actor);
        Pageable sorted = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                sortRegistry.resolve(sortKey).sort());

        Page<Assignment> page = assignmentRepository.findAll(spec, sorted);
        List<Long> ids = page.getContent().stream().map(Assignment::getId).toList();
        if (ids.isEmpty()) {
            return PageResponse.of(page, a -> AssignmentMapper.toResponse(a, false, 0));
        }

        Set<Long> completedIds = submissionRepository.findCompletedAssignmentIds(actor.getId(), ids);
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : submissionRepository.countGroupedByAssignmentId(ids)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return PageResponse.of(page, a -> AssignmentMapper.toResponse(
                a,
                completedIds.contains(a.getId()),
                counts.getOrDefault(a.getId(), 0L)));
    }

    @Transactional(readOnly = true)
    public AssignmentResponse get(Long id) {
        User actor = currentUser.get();
        Assignment assignment = findAssignment(id);
        if (isStudentOnly(actor) && !AssignmentStateFactory.of(assignment.getStatus()).visibleToStudents()) {
            throw new ResourceNotFoundException("Assignment", id);
        }
        boolean completedByMe = submissionRepository.existsByAssignmentIdAndStudentId(id, actor.getId());
        long completedCount = submissionRepository.countByAssignmentId(id);
        return AssignmentMapper.toResponse(assignment, completedByMe, completedCount);
    }

    @Transactional
    public AssignmentResponse create(AssignmentRequest request) {
        User author = currentUser.get();
        Subject subject = findSubject(request.subjectId());
        Attachment attachment = resolveAttachment(request.attachmentId(), null);

        Assignment assignment = Assignment.builder()
                .title(request.title().trim())
                .description(normalizeOptional(request.description()))
                .subject(subject)
                .author(author)
                .dueAt(request.dueAt())
                .link(normalizeOptional(request.link()))
                .attachment(attachment)
                .build();
        Assignment saved = assignmentRepository.save(assignment);
        return AssignmentMapper.toResponse(saved, false, 0);
    }

    @Transactional
    public AssignmentResponse update(Long id, AssignmentRequest request) {
        User actor = currentUser.get();
        Assignment assignment = findAssignment(id);
        requireAuthorOrAdmin(assignment, actor);
        AssignmentStateFactory.of(assignment.getStatus()).edit(assignment);

        Subject subject = findSubject(request.subjectId());
        Attachment attachment = resolveAttachment(request.attachmentId(), id);

        assignment.setTitle(request.title().trim());
        assignment.setDescription(normalizeOptional(request.description()));
        assignment.setSubject(subject);
        assignment.setDueAt(request.dueAt());
        assignment.setLink(normalizeOptional(request.link()));
        assignment.setAttachment(attachment);

        boolean completedByMe = submissionRepository.existsByAssignmentIdAndStudentId(id, actor.getId());
        long completedCount = submissionRepository.countByAssignmentId(id);
        return AssignmentMapper.toResponse(assignment, completedByMe, completedCount);
    }

    @Transactional
    public AssignmentResponse publish(Long id) {
        User actor = currentUser.get();
        Assignment assignment = findAssignment(id);
        requireAuthor(assignment, actor);
        AssignmentStateFactory.of(assignment.getStatus()).publish(assignment);
        eventPublisher.publishEvent(new ContentPublishedEvent(
                ContentType.ASSIGNMENT, assignment.getId(), assignment.getTitle(), actor.getName()));
        long completedCount = submissionRepository.countByAssignmentId(id);
        return AssignmentMapper.toResponse(assignment, false, completedCount);
    }

    @Transactional
    public AssignmentResponse close(Long id) {
        User actor = currentUser.get();
        Assignment assignment = findAssignment(id);
        requireAuthor(assignment, actor);
        AssignmentStateFactory.of(assignment.getStatus()).close(assignment);
        long completedCount = submissionRepository.countByAssignmentId(id);
        return AssignmentMapper.toResponse(assignment, false, completedCount);
    }

    @Transactional
    public void delete(Long id) {
        User actor = currentUser.get();
        Assignment assignment = findAssignment(id);
        requireAuthorOrAdmin(assignment, actor);
        commentRepository.deleteByAssignmentId(id);
        submissionRepository.deleteByAssignmentId(id);
        assignmentRepository.delete(assignment);
    }

    @Transactional
    public SubmissionResponse complete(Long id) {
        User student = currentUser.get();
        Assignment assignment = findAssignment(id);
        if (!AssignmentStateFactory.of(assignment.getStatus()).visibleToStudents()) {
            throw new ResourceNotFoundException("Assignment", id);
        }
        if (assignment.getStatus() == AssignmentStatus.CLOSED) {
            throw new BadRequestException("Assignment is closed");
        }
        if (submissionRepository.existsByAssignmentIdAndStudentId(id, student.getId())) {
            throw new ConflictException("Assignment already completed");
        }
        Submission saved = submissionRepository.save(new Submission(assignment, student, Instant.now()));
        return AssignmentMapper.toSubmissionResponse(saved);
    }

    @Transactional
    public void uncomplete(Long id) {
        User student = currentUser.get();
        Assignment assignment = findAssignment(id);
        if (!AssignmentStateFactory.of(assignment.getStatus()).visibleToStudents()) {
            throw new ResourceNotFoundException("Assignment", id);
        }
        Submission submission = submissionRepository.findByAssignmentIdAndStudentId(id, student.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Submission", id));
        submissionRepository.delete(submission);
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponse> listSubmissions(Long id) {
        findAssignment(id);
        return submissionRepository.findByAssignmentIdOrderByCompletedAtAsc(id).stream()
                .map(AssignmentMapper::toSubmissionResponse)
                .toList();
    }

    private Specification<Assignment> buildSpec(Long subjectId, String statusFilter, User actor) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (subjectId != null) {
                predicates.add(cb.equal(root.get("subject").get("id"), subjectId));
            }
            if (isStudentOnly(actor)) {
                predicates.add(root.get("status").in(List.of(AssignmentStatus.PUBLISHED, AssignmentStatus.CLOSED)));
            }
            if (statusFilter != null) {
                Subquery<Long> sub = query.subquery(Long.class);
                Root<Submission> subRoot = sub.from(Submission.class);
                sub.select(subRoot.get("id"));
                sub.where(
                        cb.equal(subRoot.get("assignment"), root),
                        cb.equal(subRoot.get("student").get("id"), actor.getId()));
                predicates.add("completed".equals(statusFilter) ? cb.exists(sub) : cb.not(cb.exists(sub)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Assignment findAssignment(Long id) {
        return assignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment", id));
    }

    private Subject findSubject(Long subjectId) {
        return subjectRepository.findById(subjectId)
                .orElseThrow(() -> new ResourceNotFoundException("Subject", subjectId));
    }

    private Attachment resolveAttachment(Long attachmentId, Long currentAssignmentId) {
        if (attachmentId == null) {
            return null;
        }
        Attachment attachment = attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", attachmentId));
        boolean inUse = currentAssignmentId == null
                ? assignmentRepository.existsByAttachmentId(attachmentId)
                : assignmentRepository.existsByAttachmentIdAndIdNot(attachmentId, currentAssignmentId);
        if (inUse) {
            throw new ConflictException("Attachment " + attachmentId + " is already attached to another assignment");
        }
        return attachment;
    }

    private static void requireAuthor(Assignment assignment, User actor) {
        if (!Objects.equals(assignment.getAuthor().getId(), actor.getId())) {
            throw new ForbiddenOperationException("Only the assignment author can perform this action");
        }
    }

    private static void requireAuthorOrAdmin(Assignment assignment, User actor) {
        boolean isAdmin = actor.hasRole(RoleName.ADMIN);
        boolean isAuthor = Objects.equals(assignment.getAuthor().getId(), actor.getId());
        if (!isAdmin && !isAuthor) {
            throw new ForbiddenOperationException("Only the assignment author or an ADMIN can modify this assignment");
        }
    }

    private static boolean isStudentOnly(User user) {
        return !user.hasRole(RoleName.TEACHER)
                && !user.hasRole(RoleName.CR)
                && !user.hasRole(RoleName.ADMIN);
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
}
