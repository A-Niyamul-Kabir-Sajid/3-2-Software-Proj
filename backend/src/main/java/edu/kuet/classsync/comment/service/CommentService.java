package edu.kuet.classsync.comment.service;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.state.AssignmentStateFactory;
import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.comment.dto.CommentRequest;
import edu.kuet.classsync.comment.dto.CommentResponse;
import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.comment.mapper.CommentMapper;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.comment.strategy.CommentVisibilityStrategy;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Assignment comment CRUD with Strategy-based visibility filtering and ownership checks. */
@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final AssignmentRepository assignmentRepository;
    private final CurrentUserProvider currentUser;
    private final Map<CommentVisibility, CommentVisibilityStrategy> visibilityStrategies;

    public CommentService(CommentRepository commentRepository,
                          AssignmentRepository assignmentRepository,
                          CurrentUserProvider currentUser,
                          Map<CommentVisibility, CommentVisibilityStrategy> visibilityStrategies) {
        this.commentRepository = commentRepository;
        this.assignmentRepository = assignmentRepository;
        this.currentUser = currentUser;
        this.visibilityStrategies = visibilityStrategies;
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> list(Long assignmentId) {
        User viewer = currentUser.get();
        findVisibleAssignment(assignmentId, viewer);
        return commentRepository.findByAssignmentIdOrderByCreatedAtAsc(assignmentId).stream()
                .filter(c -> {
                    CommentVisibilityStrategy strategy = visibilityStrategies.get(c.getVisibility());
                    return strategy != null && strategy.canView(c, viewer);
                })
                .map(CommentMapper::toResponse)
                .toList();
    }

    @Transactional
    public CommentResponse create(Long assignmentId, CommentRequest request) {
        User author = currentUser.get();
        Assignment assignment = findVisibleAssignment(assignmentId, author);
        CommentVisibility visibility = request.visibility() != null ? request.visibility() : CommentVisibility.PUBLIC;
        Comment saved = commentRepository.save(new Comment(
                assignment,
                author,
                request.text().trim(),
                visibility));
        return CommentMapper.toResponse(saved);
    }

    @Transactional
    public void delete(Long commentId) {
        User actor = currentUser.get();
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment", commentId));
        boolean isAdmin = actor.hasRole(RoleName.ADMIN);
        boolean isAuthor = Objects.equals(comment.getAuthor().getId(), actor.getId());
        if (!isAdmin && !isAuthor) {
            throw new ForbiddenOperationException("Only the comment author or an ADMIN can delete this comment");
        }
        commentRepository.delete(comment);
    }

    private Assignment findVisibleAssignment(Long assignmentId, User viewer) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment", assignmentId));
        if (isStudentOnly(viewer) && !AssignmentStateFactory.of(assignment.getStatus()).visibleToStudents()) {
            throw new ResourceNotFoundException("Assignment", assignmentId);
        }
        return assignment;
    }

    private static boolean isStudentOnly(User user) {
        return !user.hasRole(RoleName.TEACHER)
                && !user.hasRole(RoleName.CR)
                && !user.hasRole(RoleName.ADMIN);
    }
}
