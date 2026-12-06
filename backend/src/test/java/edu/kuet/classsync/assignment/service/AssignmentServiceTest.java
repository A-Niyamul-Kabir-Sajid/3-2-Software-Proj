package edu.kuet.classsync.assignment.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.assignment.dto.AssignmentRequest;
import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.assignment.strategy.AssignmentSortRegistry;
import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.common.metrics.BusinessMetrics;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AssignmentServiceTest {

    @Mock AssignmentRepository assignmentRepository;
    @Mock SubmissionRepository submissionRepository;
    @Mock CommentRepository commentRepository;
    @Mock SubjectRepository subjectRepository;
    @Mock AttachmentRepository attachmentRepository;
    @Mock CurrentUserProvider currentUser;
    @Mock AssignmentSortRegistry sortRegistry;
    @Mock BusinessMetrics businessMetrics;
    @InjectMocks AssignmentService service;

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

    private static Assignment assignment(long id, AssignmentStatus status, User author) {
        Subject subject = new Subject("CSE 3201", "Software Eng", Set.of());
        subject.setId(1L);
        Assignment a = Assignment.builder()
                .title("Lab Task")
                .subject(subject)
                .author(author)
                .status(status)
                .build();
        a.setId(id);
        return a;
    }

    @Test
    void complete_twice_throwsConflict() {
        User teacher = user(1L, RoleName.TEACHER);
        User student = user(2L, RoleName.STUDENT);
        Assignment published = assignment(10L, AssignmentStatus.PUBLISHED, teacher);

        given(currentUser.get()).willReturn(student);
        given(assignmentRepository.findById(10L)).willReturn(Optional.of(published));
        given(submissionRepository.existsByAssignmentIdAndStudentId(10L, 2L)).willReturn(true);

        assertThatThrownBy(() -> service.complete(10L))
                .isInstanceOf(ConflictException.class);
        verify(submissionRepository, never()).save(any());
        verify(businessMetrics, never()).assignmentCompleted();
    }

    @Test
    void complete_newSubmission_incrementsBusinessMetric() {
        User teacher = user(1L, RoleName.TEACHER);
        User student = user(2L, RoleName.STUDENT);
        Assignment published = assignment(10L, AssignmentStatus.PUBLISHED, teacher);
        given(currentUser.get()).willReturn(student);
        given(assignmentRepository.findById(10L)).willReturn(Optional.of(published));
        given(submissionRepository.existsByAssignmentIdAndStudentId(10L, 2L)).willReturn(false);
        given(submissionRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

        service.complete(10L);

        verify(businessMetrics).assignmentCompleted();
    }

    @Test
    void complete_closedAssignment_throwsBadRequest() {
        User teacher = user(1L, RoleName.TEACHER);
        User student = user(2L, RoleName.STUDENT);
        Assignment closed = assignment(11L, AssignmentStatus.CLOSED, teacher);

        given(currentUser.get()).willReturn(student);
        given(assignmentRepository.findById(11L)).willReturn(Optional.of(closed));

        assertThatThrownBy(() -> service.complete(11L))
                .isInstanceOf(BadRequestException.class);
        verify(submissionRepository, never()).save(any());
    }

    @Test
    void update_byNonAuthor_throwsForbidden() {
        User author = user(1L, RoleName.TEACHER);
        User otherTeacher = user(3L, RoleName.TEACHER);
        Assignment draft = assignment(12L, AssignmentStatus.DRAFT, author);

        given(currentUser.get()).willReturn(otherTeacher);
        given(assignmentRepository.findById(12L)).willReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.update(12L, new AssignmentRequest("New", "Desc", 1L, null, null, null)))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void get_draftAsStudent_throwsNotFound() {
        User teacher = user(1L, RoleName.TEACHER);
        User student = user(2L, RoleName.STUDENT);
        Assignment draft = assignment(13L, AssignmentStatus.DRAFT, teacher);

        given(currentUser.get()).willReturn(student);
        given(assignmentRepository.findById(13L)).willReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.get(13L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
