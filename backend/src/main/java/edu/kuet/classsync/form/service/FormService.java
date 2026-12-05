package edu.kuet.classsync.form.service;

import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.common.dto.PageResponse;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.form.dto.ClassFormResponse;
import edu.kuet.classsync.form.dto.FormRequest;
import edu.kuet.classsync.form.dto.FormSubmissionResponse;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.entity.FormResponse;
import edu.kuet.classsync.form.mapper.FormMapper;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.form.repository.FormResponseRepository;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Form CRUD, pending/completed filtering, and deadline-enforced student submissions. */
@Service
public class FormService {

    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.asc("deadline").nullsLast(),
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("id"));

    private final ClassFormRepository formRepository;
    private final FormResponseRepository responseRepository;
    private final CurrentUserProvider currentUser;

    public FormService(ClassFormRepository formRepository,
                       FormResponseRepository responseRepository,
                       CurrentUserProvider currentUser) {
        this.formRepository = formRepository;
        this.responseRepository = responseRepository;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public PageResponse<ClassFormResponse> list(String statusFilter, Pageable pageable) {
        User actor = currentUser.get();
        String normalizedFilter = normalizeStatusFilter(statusFilter);
        Specification<ClassForm> spec = buildSpec(normalizedFilter, actor);
        Pageable ordered = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), DEFAULT_SORT);

        Page<ClassForm> page = formRepository.findAll(spec, ordered);
        List<Long> ids = page.getContent().stream().map(ClassForm::getId).toList();
        if (ids.isEmpty()) {
            return PageResponse.of(page, f -> FormMapper.toResponse(f, false, 0));
        }

        Set<Long> submittedIds = responseRepository.findSubmittedFormIds(actor.getId(), ids);
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : responseRepository.countGroupedByFormId(ids)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return PageResponse.of(page, f -> FormMapper.toResponse(
                f,
                submittedIds.contains(f.getId()),
                counts.getOrDefault(f.getId(), 0L)));
    }

    @Transactional(readOnly = true)
    public ClassFormResponse get(Long id) {
        User actor = currentUser.get();
        ClassForm form = findForm(id);
        boolean submittedByMe = responseRepository.existsByFormIdAndStudentId(id, actor.getId());
        long submittedCount = responseRepository.countByFormId(id);
        return FormMapper.toResponse(form, submittedByMe, submittedCount);
    }

    @Transactional
    public ClassFormResponse create(FormRequest request) {
        User author = currentUser.get();
        ClassForm saved = formRepository.save(new ClassForm(
                request.title().trim(),
                normalizeOptional(request.description()),
                request.url().trim(),
                request.deadline(),
                author));
        return FormMapper.toResponse(saved, false, 0);
    }

    @Transactional
    public ClassFormResponse update(Long id, FormRequest request) {
        User actor = currentUser.get();
        ClassForm form = findForm(id);
        requireAuthorOrAdmin(form, actor);
        form.setTitle(request.title().trim());
        form.setDescription(normalizeOptional(request.description()));
        form.setUrl(request.url().trim());
        form.setDeadline(request.deadline());

        boolean submittedByMe = responseRepository.existsByFormIdAndStudentId(id, actor.getId());
        long submittedCount = responseRepository.countByFormId(id);
        return FormMapper.toResponse(form, submittedByMe, submittedCount);
    }

    @Transactional
    public void delete(Long id) {
        User actor = currentUser.get();
        ClassForm form = findForm(id);
        requireAuthorOrAdmin(form, actor);
        responseRepository.deleteByFormId(id);
        formRepository.delete(form);
    }

    @Transactional
    public FormSubmissionResponse submit(Long id) {
        User student = currentUser.get();
        ClassForm form = findForm(id);
        if (form.getDeadline() != null && Instant.now().isAfter(form.getDeadline())) {
            throw new BadRequestException("Form deadline has passed");
        }
        if (responseRepository.existsByFormIdAndStudentId(id, student.getId())) {
            throw new ConflictException("Form already submitted");
        }
        FormResponse saved = responseRepository.save(new FormResponse(form, student, Instant.now()));
        return FormMapper.toSubmissionResponse(saved);
    }

    @Transactional
    public void unsubmit(Long id) {
        User student = currentUser.get();
        findForm(id);
        FormResponse existing = responseRepository.findByFormIdAndStudentId(id, student.getId())
                .orElseThrow(() -> new ResourceNotFoundException("FormResponse", id));
        responseRepository.delete(existing);
    }

    private static Specification<ClassForm> buildSpec(String statusFilter, User actor) {
        return (root, query, cb) -> {
            var legacyOnly = cb.isNull(root.get("classroom"));
            if (statusFilter == null) {
                return legacyOnly;
            }
            Subquery<Long> sub = query.subquery(Long.class);
            Root<FormResponse> subRoot = sub.from(FormResponse.class);
            sub.select(subRoot.get("id"));
            sub.where(
                    cb.equal(subRoot.get("form"), root),
                    cb.equal(subRoot.get("student").get("id"), actor.getId()));
            var statusPredicate = "completed".equals(statusFilter) ? cb.exists(sub) : cb.not(cb.exists(sub));
            return cb.and(legacyOnly, statusPredicate);
        };
    }

    private ClassForm findForm(Long id) {
        return formRepository.findById(id)
                .filter(f -> f.getClassroom() == null)
                .orElseThrow(() -> new ResourceNotFoundException("ClassForm", id));
    }

    private static void requireAuthorOrAdmin(ClassForm form, User actor) {
        boolean isAdmin = actor.hasRole(RoleName.ADMIN);
        boolean isAuthor = Objects.equals(form.getAuthor().getId(), actor.getId());
        if (!isAdmin && !isAuthor) {
            throw new ForbiddenOperationException("Only the form author or an ADMIN can modify this form");
        }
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
