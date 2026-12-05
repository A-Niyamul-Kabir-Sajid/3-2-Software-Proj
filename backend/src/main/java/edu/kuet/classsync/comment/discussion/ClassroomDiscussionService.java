package edu.kuet.classsync.comment.discussion;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.state.AssignmentStateFactory;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomMemberRepository;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationService;
import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * E13 threaded classroom assignment discussions with explicit recipient membership,
 * server-enforced audience narrowing on private replies, and filtered counts/search.
 */
@Service
public class ClassroomDiscussionService {

    private final ClassroomService classrooms;
    private final ClassroomMemberRepository memberRepository;
    private final AssignmentRepository assignmentRepository;
    private final CommentRepository commentRepository;
    private final ClassroomNotificationService notificationService;

    public ClassroomDiscussionService(
            ClassroomService classrooms,
            ClassroomMemberRepository memberRepository,
            AssignmentRepository assignmentRepository,
            CommentRepository commentRepository,
            ClassroomNotificationService notificationService) {
        this.classrooms = classrooms;
        this.memberRepository = memberRepository;
        this.assignmentRepository = assignmentRepository;
        this.commentRepository = commentRepository;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<DiscussionParticipant> listEligibleRecipients(Long roomId, Long assignmentId) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        Assignment assignment = findVisibleAssignment(roomId, assignmentId, viewer.getUser());
        Long assignmentAuthorId = assignment.getAuthor().getId();
        Long viewerId = viewer.getUser().getId();

        return memberRepository.findByRoomIdAndApprovedTrueOrderById(roomId).stream()
                .map(m -> new DiscussionParticipant(
                        m.getUser().getId(),
                        m.getUser().getName(),
                        m.getRole(),
                        Objects.equals(m.getUser().getId(), assignmentAuthorId),
                        Objects.equals(m.getUser().getId(), viewerId)))
                .toList();
    }

    @Transactional(readOnly = true)
    public DiscussionThreadResponse getDiscussion(Long roomId, Long assignmentId, String query) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        Assignment assignment = findVisibleAssignment(roomId, assignmentId, viewer.getUser());
        Map<Long, ClassroomMember> approved = approvedMembersByUserId(roomId);
        List<Comment> all = commentRepository.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(roomId, assignmentId);

        Long viewerId = viewer.getUser().getId();
        Map<Long, Comment> byId = indexById(all);
        List<Comment> visibleFlat = all.stream()
                .filter(c -> isVisible(c, viewerId, approved, byId))
                .toList();

        List<ClassroomCommentResponse> tree = buildTree(visibleFlat, approved);
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            tree = filterTreeByQuery(tree, q);
        }
        int totalVisible = countNodes(tree);
        return new DiscussionThreadResponse(assignmentId, assignment.getAuthor().getId(), totalVisible, tree);
    }

    @Transactional
    public ClassroomCommentResponse createComment(Long roomId, Long assignmentId, ClassroomCommentRequest request) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Assignment assignment = findVisibleAssignment(roomId, assignmentId, actor.getUser());
        if (assignment.getStatus() == AssignmentStatus.ARCHIVED) {
            throw new BadRequestException("Cannot comment on an archived assignment");
        }

        Map<Long, ClassroomMember> approved = approvedMembersByUserId(roomId);
        Long actorId = actor.getUser().getId();
        Comment parent = null;
        if (request.parentId() != null) {
            parent = commentRepository.findByIdAndClassroomId(request.parentId(), roomId)
                    .filter(c -> Objects.equals(c.getAssignment().getId(), assignmentId))
                    .orElseThrow(() -> new ResourceNotFoundException("Comment", request.parentId()));
            List<Comment> all = commentRepository.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(roomId, assignmentId);
            if (!isVisible(parent, actorId, approved, indexById(all))) {
                throw new ForbiddenOperationException("You do not have access to reply to this comment");
            }
        }

        boolean privateParent = parent != null && parent.getVisibility() != CommentVisibility.PUBLIC;
        CommentVisibility resolvedVisibility = resolveVisibility(request.visibility(), privateParent);
        if (privateParent && resolvedVisibility == CommentVisibility.PUBLIC) {
            throw new BadRequestException("Replies to a private comment must remain private");
        }

        List<User> resolvedRecipients = List.of();
        if (resolvedVisibility != CommentVisibility.PUBLIC) {
            List<Long> requestedIds = resolveRequestedRecipientIds(request, resolvedVisibility, assignment);
            if (requestedIds.isEmpty()) {
                throw new BadRequestException("Select at least one recipient for a private comment");
            }
            Set<Long> replyAudience = new LinkedHashSet<>();
            replyAudience.add(actorId);
            for (Long recipientId : requestedIds) {
                if (recipientId == null || !approved.containsKey(recipientId)) {
                    throw new BadRequestException("All recipients must be approved members of this classroom");
                }
                replyAudience.add(recipientId);
            }
            if (privateParent) {
                Set<Long> parentAudience = effectiveAudience(parent, approved);
                if (!parentAudience.containsAll(replyAudience)) {
                    throw new BadRequestException(
                            "Private reply audience must be a subset of the parent comment's audience");
                }
            }
            resolvedRecipients = replyAudience.stream()
                    .map(id -> approved.get(id).getUser())
                    .toList();
            // Store explicit private exchanges strictly as PRIVATE so assignment teacher
            // ownership never grants implicit access on later reads or replies.
            resolvedVisibility = CommentVisibility.PRIVATE;
        }

        Comment saved = commentRepository.saveAndFlush(new Comment(
                actor.getRoom(),
                assignment,
                parent,
                actor.getUser(),
                request.text().trim(),
                resolvedVisibility,
                resolvedRecipients));

        String snippet = saved.getText().length() <= 140
                ? saved.getText()
                : saved.getText().substring(0, 137) + "...";
        if (resolvedVisibility == CommentVisibility.PUBLIC) {
            notificationService.publishIfAbsent(
                    actor.getRoom(),
                    null,
                    actor.getUser(),
                    "COMMENT_POSTED",
                    "New comment on " + assignment.getTitle(),
                    actor.getUser().getName() + ": " + snippet,
                    "comment:" + saved.getId());
        } else {
            List<User> privateTargets = resolvedRecipients.stream()
                    .filter(u -> !Objects.equals(u.getId(), actorId))
                    .toList();
            notificationService.publishPrivateIfAbsent(
                    actor.getRoom(),
                    actor.getUser(),
                    privateTargets,
                    "PRIVATE_COMMENT_POSTED",
                    "Private discussion on " + assignment.getTitle(),
                    actor.getUser().getName() + ": " + snippet,
                    "comment:" + saved.getId());
        }

        List<ParticipantSummary> recipientViews = toRecipientSummaries(saved, approved);
        ClassroomMember authorMember = approved.get(actorId);
        ParticipantSummary authorSummary = new ParticipantSummary(
                actorId,
                actor.getUser().getName(),
                authorMember != null ? authorMember.getRole() : actor.getRole());
        return new ClassroomCommentResponse(
                saved.getId(),
                assignmentId,
                parent == null ? null : parent.getId(),
                authorSummary,
                saved.getText(),
                saved.getVisibility(),
                recipientViews,
                0,
                saved.getCreatedAt(),
                List.of());
    }

    @Transactional
    public void deleteComment(Long roomId, Long commentId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Comment target = commentRepository.findByIdAndClassroomId(commentId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment", commentId));
        if (!Objects.equals(target.getAuthor().getId(), actor.getUser().getId())) {
            throw new ForbiddenOperationException("Only the comment author can delete this comment");
        }
        Long assignmentId = target.getAssignment().getId();
        List<Comment> all = commentRepository.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(roomId, assignmentId);
        Map<Long, List<Long>> childrenByParent = new HashMap<>();
        for (Comment c : all) {
            if (c.getParent() != null) {
                childrenByParent.computeIfAbsent(c.getParent().getId(), ignored -> new ArrayList<>()).add(c.getId());
            }
        }
        List<Long> toDelete = collectSubtreeIds(commentId, childrenByParent);
        commentRepository.clearParentsByIdIn(toDelete);
        commentRepository.deleteAllById(toDelete);
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> countVisibleCommentsByAssignment(Long roomId, Collection<Long> assignmentIds, Long viewerId) {
        if (assignmentIds == null || assignmentIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, ClassroomMember> approved = approvedMembersByUserId(roomId);
        if (!approved.containsKey(viewerId)) {
            return Map.of();
        }
        List<Comment> all = commentRepository.findByClassroomIdAndAssignmentIdInOrderByCreatedAtAscIdAsc(roomId, assignmentIds);
        Map<Long, Comment> byId = indexById(all);
        Map<Long, Long> counts = new HashMap<>();
        for (Comment c : all) {
            if (isVisible(c, viewerId, approved, byId)) {
                counts.merge(c.getAssignment().getId(), 1L, Long::sum);
            }
        }
        return counts;
    }

    private Assignment findVisibleAssignment(Long roomId, Long assignmentId, User viewer) {
        Assignment a = assignmentRepository.findById(assignmentId)
                .filter(asg -> asg.getClassroom() != null && Objects.equals(asg.getClassroom().getId(), roomId))
                .orElseThrow(() -> new ResourceNotFoundException("Assignment", assignmentId));
        if (Objects.equals(a.getAuthor().getId(), viewer.getId())) {
            return a;
        }
        if (!AssignmentStateFactory.of(a.getStatus()).visibleToStudents()) {
            throw new ResourceNotFoundException("Assignment", assignmentId);
        }
        return a;
    }

    private Map<Long, ClassroomMember> approvedMembersByUserId(Long roomId) {
        Map<Long, ClassroomMember> map = new LinkedHashMap<>();
        for (ClassroomMember m : memberRepository.findByRoomIdAndApprovedTrueOrderById(roomId)) {
            map.put(m.getUser().getId(), m);
        }
        return map;
    }

    private static Map<Long, Comment> indexById(List<Comment> comments) {
        Map<Long, Comment> byId = new LinkedHashMap<>();
        for (Comment c : comments) {
            if (c.getId() != null) {
                byId.put(c.getId(), c);
            }
        }
        return byId;
    }

    private static CommentVisibility resolveVisibility(CommentVisibility requested, boolean privateParent) {
        if (requested == null) {
            return privateParent ? CommentVisibility.PRIVATE : CommentVisibility.PUBLIC;
        }
        return requested;
    }

    private static List<Long> resolveRequestedRecipientIds(
            ClassroomCommentRequest request, CommentVisibility requestedVisibility, Assignment assignment) {
        if (request.recipientIds() != null && !request.recipientIds().isEmpty()) {
            return request.recipientIds();
        }
        if (requestedVisibility == CommentVisibility.TEACHER_ONLY && assignment.getAuthor() != null) {
            return List.of(assignment.getAuthor().getId());
        }
        return List.of();
    }

    private boolean isVisible(
            Comment comment, Long viewerId, Map<Long, ClassroomMember> approved, Map<Long, Comment> byId) {
        if (!approved.containsKey(viewerId)) {
            return false;
        }
        Comment cursor = comment;
        Set<Long> visited = new HashSet<>();
        while (cursor != null) {
            if (cursor.getId() != null && !visited.add(cursor.getId())) {
                return false;
            }
            if (!effectiveAudience(cursor, approved).contains(viewerId)) {
                return false;
            }
            Comment parent = cursor.getParent();
            if (parent == null) {
                break;
            }
            cursor = parent.getId() != null && byId.containsKey(parent.getId()) ? byId.get(parent.getId()) : parent;
        }
        return true;
    }

    private Set<Long> effectiveAudience(Comment comment, Map<Long, ClassroomMember> approved) {
        if (comment.getVisibility() == CommentVisibility.PUBLIC) {
            return approved.keySet();
        }
        if (comment.getVisibility() == CommentVisibility.TEACHER_ONLY && comment.getRecipients().isEmpty()) {
            // Unmigrated legacy fallback only when explicit recipients have not been backfilled yet.
            Set<Long> audience = new LinkedHashSet<>();
            if (comment.getAuthor() != null && approved.containsKey(comment.getAuthor().getId())) {
                audience.add(comment.getAuthor().getId());
            }
            if (comment.getAssignment() != null && comment.getAssignment().getAuthor() != null
                    && approved.containsKey(comment.getAssignment().getAuthor().getId())) {
                audience.add(comment.getAssignment().getAuthor().getId());
            }
            for (ClassroomMember m : approved.values()) {
                if (m.getRole() == RoleName.TEACHER) {
                    audience.add(m.getUser().getId());
                }
            }
            return audience;
        }
        // PRIVATE or migrated TEACHER_ONLY: author + explicit recipients intersected with active members.
        Set<Long> audience = new LinkedHashSet<>();
        if (comment.getAuthor() != null && approved.containsKey(comment.getAuthor().getId())) {
            audience.add(comment.getAuthor().getId());
        }
        for (User recipient : comment.getRecipients()) {
            if (recipient.getId() != null && approved.containsKey(recipient.getId())) {
                audience.add(recipient.getId());
            }
        }
        return audience;
    }

    private List<ParticipantSummary> toRecipientSummaries(Comment comment, Map<Long, ClassroomMember> approved) {
        if (comment.getVisibility() == CommentVisibility.PUBLIC) {
            return List.of();
        }
        Set<Long> audience = effectiveAudience(comment, approved);
        return approved.values().stream()
                .filter(m -> audience.contains(m.getUser().getId()))
                .map(m -> new ParticipantSummary(m.getUser().getId(), m.getUser().getName(), m.getRole()))
                .toList();
    }

    private List<ClassroomCommentResponse> buildTree(
            List<Comment> visibleFlat, Map<Long, ClassroomMember> approved) {
        Map<Long, List<Comment>> childrenByParentId = new LinkedHashMap<>();
        List<Comment> roots = new ArrayList<>();
        Set<Long> visibleIds = new HashSet<>();
        for (Comment c : visibleFlat) {
            visibleIds.add(c.getId());
        }
        for (Comment c : visibleFlat) {
            Long parentId = c.getParent() == null ? null : c.getParent().getId();
            if (parentId == null || !visibleIds.contains(parentId)) {
                roots.add(c);
            } else {
                childrenByParentId.computeIfAbsent(parentId, ignored -> new ArrayList<>()).add(c);
            }
        }
        List<ClassroomCommentResponse> result = new ArrayList<>();
        for (Comment root : roots) {
            result.add(toNode(root, childrenByParentId, approved));
        }
        return result;
    }

    private ClassroomCommentResponse toNode(
            Comment comment, Map<Long, List<Comment>> childrenByParentId, Map<Long, ClassroomMember> approved) {
        List<Comment> childEntities = childrenByParentId.getOrDefault(comment.getId(), List.of());
        List<ClassroomCommentResponse> replies = new ArrayList<>(childEntities.size());
        int descendantCount = 0;
        for (Comment child : childEntities) {
            ClassroomCommentResponse childNode = toNode(child, childrenByParentId, approved);
            replies.add(childNode);
            descendantCount += 1 + childNode.visibleReplyCount();
        }
        ClassroomMember authorMember = approved.get(comment.getAuthor().getId());
        ParticipantSummary author = new ParticipantSummary(
                comment.getAuthor().getId(),
                comment.getAuthor().getName(),
                authorMember != null ? authorMember.getRole() : RoleName.STUDENT);
        return new ClassroomCommentResponse(
                comment.getId(),
                comment.getAssignment().getId(),
                comment.getParent() == null ? null : comment.getParent().getId(),
                author,
                comment.getText(),
                comment.getVisibility(),
                toRecipientSummaries(comment, approved),
                descendantCount,
                comment.getCreatedAt(),
                List.copyOf(replies));
    }

    private static List<ClassroomCommentResponse> filterTreeByQuery(
            List<ClassroomCommentResponse> nodes, String q) {
        List<ClassroomCommentResponse> filtered = new ArrayList<>();
        for (ClassroomCommentResponse node : nodes) {
            List<ClassroomCommentResponse> filteredReplies = filterTreeByQuery(node.replies(), q);
            boolean selfMatches = (node.text() != null && node.text().toLowerCase(Locale.ROOT).contains(q))
                    || (node.author() != null && node.author().name() != null
                            && node.author().name().toLowerCase(Locale.ROOT).contains(q));
            if (selfMatches || !filteredReplies.isEmpty()) {
                int count = countNodes(filteredReplies);
                filtered.add(new ClassroomCommentResponse(
                        node.id(),
                        node.assignmentId(),
                        node.parentId(),
                        node.author(),
                        node.text(),
                        node.visibility(),
                        node.recipients(),
                        count,
                        node.createdAt(),
                        filteredReplies));
            }
        }
        return filtered;
    }

    private static int countNodes(List<ClassroomCommentResponse> nodes) {
        int total = 0;
        for (ClassroomCommentResponse node : nodes) {
            total += 1 + node.visibleReplyCount();
        }
        return total;
    }

    private static List<Long> collectSubtreeIds(Long rootId, Map<Long, List<Long>> childrenByParent) {
        List<Long> ids = new ArrayList<>();
        Deque<Long> queue = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        queue.add(rootId);
        seen.add(rootId);
        while (!queue.isEmpty()) {
            Long id = queue.poll();
            ids.add(id);
            for (Long childId : childrenByParent.getOrDefault(id, List.of())) {
                if (seen.add(childId)) {
                    queue.add(childId);
                }
            }
        }
        return ids;
    }
}
