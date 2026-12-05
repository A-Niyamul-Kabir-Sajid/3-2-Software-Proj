package edu.kuet.classsync.comment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.comment.dto.CommentResponse;
import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.comment.strategy.CommentVisibilityStrategy;
import edu.kuet.classsync.comment.strategy.PublicVisibility;
import edu.kuet.classsync.comment.strategy.TeacherOnlyVisibility;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock CommentRepository commentRepository;
    @Mock AssignmentRepository assignmentRepository;
    @Mock CurrentUserProvider currentUser;

    private CommentService service;

    @BeforeEach
    void setUp() {
        Map<CommentVisibility, CommentVisibilityStrategy> strategies = Map.of(
                CommentVisibility.PUBLIC, new PublicVisibility(),
                CommentVisibility.TEACHER_ONLY, new TeacherOnlyVisibility());
        service = new CommentService(commentRepository, assignmentRepository, currentUser, strategies);
    }

    private static User user(long id, RoleName role) {
        User u = User.builder()
                .name("User " + id)
                .email("u" + id + "@kuet.ac.bd")
                .passwordHash("h")
                .role(new Role(role))
                .build();
        u.setId(id);
        return u;
    }

    private static Assignment publishedAssignment(long id, User author) {
        Subject subject = new Subject("CSE 3201", "Software Eng", Set.of());
        subject.setId(1L);
        Assignment a = Assignment.builder()
                .title("Lab 1")
                .subject(subject)
                .author(author)
                .status(AssignmentStatus.PUBLISHED)
                .build();
        a.setId(id);
        return a;
    }

    @Test
    void list_asStudent_hidesOthersTeacherOnlyComments() {
        User teacher = user(1L, RoleName.TEACHER);
        User studentA = user(2L, RoleName.STUDENT);
        User studentB = user(3L, RoleName.STUDENT);
        Assignment assignment = publishedAssignment(10L, teacher);

        Comment publicComment = new Comment(assignment, teacher, "Public note", CommentVisibility.PUBLIC);
        publicComment.setId(100L);
        Comment ownPrivate = new Comment(assignment, studentA, "My private question", CommentVisibility.TEACHER_ONLY);
        ownPrivate.setId(101L);
        Comment othersPrivate = new Comment(assignment, studentB, "Student B private question", CommentVisibility.TEACHER_ONLY);
        othersPrivate.setId(102L);

        given(currentUser.get()).willReturn(studentA);
        given(assignmentRepository.findById(10L)).willReturn(Optional.of(assignment));
        given(commentRepository.findByAssignmentIdOrderByCreatedAtAsc(10L))
                .willReturn(List.of(publicComment, ownPrivate, othersPrivate));

        List<CommentResponse> visible = service.list(10L);

        assertThat(visible).extracting(CommentResponse::id).containsExactly(100L, 101L);
    }

    @Test
    void list_asTeacher_showsAllTeacherOnlyComments() {
        User cr = user(1L, RoleName.CR);
        User teacher = user(4L, RoleName.TEACHER);
        User studentB = user(3L, RoleName.STUDENT);
        Assignment assignment = publishedAssignment(10L, cr);

        Comment publicComment = new Comment(assignment, cr, "Public note", CommentVisibility.PUBLIC);
        publicComment.setId(100L);
        Comment studentPrivate = new Comment(assignment, studentB, "Private question", CommentVisibility.TEACHER_ONLY);
        studentPrivate.setId(102L);

        given(currentUser.get()).willReturn(teacher);
        given(assignmentRepository.findById(10L)).willReturn(Optional.of(assignment));
        given(commentRepository.findByAssignmentIdOrderByCreatedAtAsc(10L))
                .willReturn(List.of(publicComment, studentPrivate));

        List<CommentResponse> visible = service.list(10L);

        assertThat(visible).extracting(CommentResponse::id).containsExactly(100L, 102L);
    }

    @Test
    void delete_byNonAuthor_throwsForbidden() {
        User author = user(2L, RoleName.STUDENT);
        User otherStudent = user(3L, RoleName.STUDENT);
        Assignment assignment = publishedAssignment(10L, user(1L, RoleName.TEACHER));
        Comment comment = new Comment(assignment, author, "Hello", CommentVisibility.PUBLIC);
        comment.setId(55L);

        given(currentUser.get()).willReturn(otherStudent);
        given(commentRepository.findById(55L)).willReturn(Optional.of(comment));

        assertThatThrownBy(() -> service.delete(55L))
                .isInstanceOf(ForbiddenOperationException.class);
        verify(commentRepository, never()).delete(comment);
    }
}
