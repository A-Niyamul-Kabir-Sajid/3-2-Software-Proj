package edu.kuet.classsync.comment.discussion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomMemberRepository;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationService;
import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClassroomDiscussionServiceTest {

    @Mock ClassroomService classrooms;
    @Mock ClassroomMemberRepository memberRepository;
    @Mock AssignmentRepository assignmentRepository;
    @Mock CommentRepository commentRepository;
    @Mock ClassroomNotificationService notificationService;

    ClassroomDiscussionService service;

    private Classroom room;
    private User teacher;
    private User ana;
    private User ben;
    private User chen;
    private ClassroomMember teacherMember;
    private ClassroomMember anaMember;
    private ClassroomMember benMember;
    private ClassroomMember chenMember;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        service = new ClassroomDiscussionService(
                classrooms, memberRepository, assignmentRepository, commentRepository, notificationService);

        room = mock(Classroom.class);
        lenient().when(room.getId()).thenReturn(1L);

        teacher = user(1L, "Teacher", RoleName.TEACHER);
        ana = user(2L, "Ana", RoleName.STUDENT);
        ben = user(3L, "Ben", RoleName.STUDENT);
        chen = user(4L, "Chen", RoleName.STUDENT);

        teacherMember = member(teacher, RoleName.TEACHER);
        anaMember = member(ana, RoleName.STUDENT);
        benMember = member(ben, RoleName.STUDENT);
        chenMember = member(chen, RoleName.STUDENT);

        Subject subject = new Subject("CSE-3220", "Software Proj", Set.of(teacher));
        subject.setId(50L);
        assignment = Assignment.builder()
                .classroom(room)
                .title("Lab Project")
                .subject(subject)
                .author(teacher)
                .status(AssignmentStatus.PUBLISHED)
                .build();
        assignment.setId(10L);

        lenient().when(assignmentRepository.findById(10L)).thenReturn(Optional.of(assignment));
        lenient().when(memberRepository.findByRoomIdAndApprovedTrueOrderById(1L))
                .thenReturn(List.of(teacherMember, anaMember, benMember, chenMember));
    }

    private static User user(long id, String name, RoleName role) {
        User u = User.builder()
                .name(name)
                .email("u" + id + "@kuet.ac.bd")
                .passwordHash("h")
                .role(new Role(role))
                .build();
        u.setId(id);
        return u;
    }

    private ClassroomMember member(User u, RoleName role) {
        ClassroomMember m = mock(ClassroomMember.class);
        lenient().when(m.getRoom()).thenReturn(room);
        lenient().when(m.getUser()).thenReturn(u);
        lenient().when(m.getRole()).thenReturn(role);
        lenient().when(m.isApproved()).thenReturn(true);
        return m;
    }

    @Test
    void publicToPrivateToNarrowerPrivate_filtersTreeAndCountsPerViewer() {
        Comment pubRoot = new Comment(room, assignment, null, teacher, "Deadline Friday", CommentVisibility.PUBLIC, List.of());
        pubRoot.setId(100L);
        Comment privToThree = new Comment(
                room, assignment, pubRoot, ana, "Need teammate check", CommentVisibility.PRIVATE, List.of(ana, ben, chen));
        privToThree.setId(101L);
        Comment narrowerTwo = new Comment(
                room, assignment, privToThree, ben, "Just us two", CommentVisibility.PRIVATE, List.of(ana, ben));
        narrowerTwo.setId(102L);

        given(commentRepository.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(1L, 10L))
                .willReturn(List.of(pubRoot, privToThree, narrowerTwo));

        // Ana and Ben see all 3 nodes and visibleReplyCount = 2 on root, 1 on privToThree
        given(classrooms.requireMember(1L)).willReturn(anaMember);
        DiscussionThreadResponse anaThread = service.getDiscussion(1L, 10L, "");
        assertThat(anaThread.totalVisibleCount()).isEqualTo(3);
        assertThat(anaThread.comments().get(0).visibleReplyCount()).isEqualTo(2);
        assertThat(anaThread.comments().get(0).replies().get(0).replies()).hasSize(1);

        // Chen sees pubRoot and privToThree, NOT narrowerTwo (visibleReplyCount reflects only Chen's view)
        given(classrooms.requireMember(1L)).willReturn(chenMember);
        DiscussionThreadResponse chenThread = service.getDiscussion(1L, 10L, "");
        assertThat(chenThread.totalVisibleCount()).isEqualTo(2);
        assertThat(chenThread.comments().get(0).visibleReplyCount()).isEqualTo(1);
        assertThat(chenThread.comments().get(0).replies().get(0).visibleReplyCount()).isZero();
        assertThat(chenThread.comments().get(0).replies().get(0).replies()).isEmpty();

        // Assignment teacher was NOT included in privToThree -> sees ONLY pubRoot with visibleReplyCount = 0
        given(classrooms.requireMember(1L)).willReturn(teacherMember);
        DiscussionThreadResponse teacherThread = service.getDiscussion(1L, 10L, "");
        assertThat(teacherThread.totalVisibleCount()).isEqualTo(1);
        assertThat(teacherThread.comments().get(0).visibleReplyCount()).isZero();
        assertThat(teacherThread.comments().get(0).replies()).isEmpty();
    }

    @Test
    void privateParent_rejectsPublicReply() {
        Comment privRoot = new Comment(
                room, assignment, null, ana, "Private parent", CommentVisibility.PRIVATE, List.of(ana, ben));
        privRoot.setId(200L);

        given(classrooms.requireMember(1L)).willReturn(benMember);
        given(commentRepository.findByIdAndClassroomId(200L, 1L)).willReturn(Optional.of(privRoot));
        given(commentRepository.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(1L, 10L))
                .willReturn(List.of(privRoot));

        assertThatThrownBy(() -> service.createComment(1L, 10L,
                new ClassroomCommentRequest(200L, "Leak publicly", CommentVisibility.PUBLIC, List.of())))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("remain private");
        verify(commentRepository, never()).save(any());
    }

    @Test
    void privateParent_rejectsAddingOutsiderOrUnincludedTeacher() {
        Comment privToThree = new Comment(
                room, assignment, null, ana, "Between Ana, Ben, Chen", CommentVisibility.PRIVATE, List.of(ana, ben, chen));
        privToThree.setId(201L);

        given(classrooms.requireMember(1L)).willReturn(benMember);
        given(commentRepository.findByIdAndClassroomId(201L, 1L)).willReturn(Optional.of(privToThree));
        given(commentRepository.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(1L, 10L))
                .willReturn(List.of(privToThree));

        // Teacher is assignment author, NOT in parent's audience -> must be rejected
        assertThatThrownBy(() -> service.createComment(1L, 10L,
                new ClassroomCommentRequest(201L, "Adding teacher", CommentVisibility.PRIVATE, List.of(ana.getId(), teacher.getId()))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("subset");
        verify(commentRepository, never()).save(any());
    }

    @Test
    void privateComment_rejectsNonMemberOrEmptyRecipients() {
        given(classrooms.requireMember(1L)).willReturn(anaMember);

        assertThatThrownBy(() -> service.createComment(1L, 10L,
                new ClassroomCommentRequest(null, "Empty list", CommentVisibility.PRIVATE, List.of())))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.createComment(1L, 10L,
                new ClassroomCommentRequest(null, "Non member", CommentVisibility.PRIVATE, List.of(999L))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("approved members");
    }

    @Test
    void replyToInvisiblePrivateParent_throwsForbidden() {
        Comment privTwo = new Comment(
                room, assignment, null, ana, "Only Ana & Ben", CommentVisibility.PRIVATE, List.of(ana, ben));
        privTwo.setId(202L);

        given(classrooms.requireMember(1L)).willReturn(teacherMember);
        given(commentRepository.findByIdAndClassroomId(202L, 1L)).willReturn(Optional.of(privTwo));
        given(commentRepository.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(1L, 10L))
                .willReturn(List.of(privTwo));

        assertThatThrownBy(() -> service.createComment(1L, 10L,
                new ClassroomCommentRequest(202L, "Should fail", CommentVisibility.PRIVATE, List.of(ana.getId()))))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void searchQuery_onlySearchesVisibleCommentsAndNeverLeaksHiddenText() {
        Comment pubRoot = new Comment(room, assignment, null, teacher, "General prompt", CommentVisibility.PUBLIC, List.of());
        pubRoot.setId(300L);
        Comment hiddenSecret = new Comment(
                room, assignment, pubRoot, ana, "Confidential secret phrase", CommentVisibility.PRIVATE, List.of(ana, ben));
        hiddenSecret.setId(301L);

        given(commentRepository.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(1L, 10L))
                .willReturn(List.of(pubRoot, hiddenSecret));

        given(classrooms.requireMember(1L)).willReturn(chenMember);
        DiscussionThreadResponse chenSearch = service.getDiscussion(1L, 10L, "secret");
        assertThat(chenSearch.totalVisibleCount()).isZero();
        assertThat(chenSearch.comments()).isEmpty();

        given(classrooms.requireMember(1L)).willReturn(benMember);
        DiscussionThreadResponse benSearch = service.getDiscussion(1L, 10L, "secret");
        assertThat(benSearch.totalVisibleCount()).isEqualTo(2);
        assertThat(benSearch.comments().get(0).replies()).hasSize(1);
    }

    @Test
    void deleteComment_enforcesAuthorOnlyAndDeletesDescendants() {
        Comment root = new Comment(room, assignment, null, ana, "Root", CommentVisibility.PRIVATE, List.of(ana, ben));
        root.setId(400L);
        Comment child = new Comment(room, assignment, root, ben, "Reply", CommentVisibility.PRIVATE, List.of(ana, ben));
        child.setId(401L);

        given(commentRepository.findByIdAndClassroomId(400L, 1L)).willReturn(Optional.of(root));

        // Teacher cannot delete Ana's comment
        given(classrooms.requireMember(1L)).willReturn(teacherMember);
        assertThatThrownBy(() -> service.deleteComment(1L, 400L))
                .isInstanceOf(ForbiddenOperationException.class);

        // Author Ana deletes root and cascades child
        given(classrooms.requireMember(1L)).willReturn(anaMember);
        given(commentRepository.findByClassroomIdAndAssignmentIdOrderByCreatedAtAscIdAsc(1L, 10L))
                .willReturn(List.of(root, child));

        service.deleteComment(1L, 400L);

        verify(commentRepository).clearParentsByIdIn(List.of(400L, 401L));
        verify(commentRepository).deleteAllById(List.of(400L, 401L));
    }
}
