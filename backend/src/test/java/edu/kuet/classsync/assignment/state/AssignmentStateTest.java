package edu.kuet.classsync.assignment.state;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AssignmentStateTest {

    private static Assignment assignmentWithStatus(AssignmentStatus status) {
        User author = User.builder()
                .name("Teacher")
                .email("t@kuet.ac.bd")
                .passwordHash("h")
                .role(new Role(RoleName.TEACHER))
                .build();
        Subject subject = new Subject("CSE 3201", "Software Eng", Set.of());
        return Assignment.builder()
                .title("Lab 1")
                .subject(subject)
                .author(author)
                .status(status)
                .build();
    }

    @Test
    void draft_publish_becomesPublished() {
        Assignment assignment = assignmentWithStatus(AssignmentStatus.DRAFT);
        AssignmentState state = AssignmentStateFactory.of(assignment.getStatus());

        assertThat(state.visibleToStudents()).isFalse();
        state.publish(assignment);

        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.PUBLISHED);
    }

    @Test
    void closed_edit_throwsBadRequest() {
        Assignment assignment = assignmentWithStatus(AssignmentStatus.CLOSED);
        AssignmentState state = AssignmentStateFactory.of(assignment.getStatus());

        assertThat(state.visibleToStudents()).isTrue();
        assertThatThrownBy(() -> state.edit(assignment))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Assignment is closed");
    }

    @Test
    void draft_close_throwsBadRequest() {
        Assignment assignment = assignmentWithStatus(AssignmentStatus.DRAFT);
        AssignmentState state = AssignmentStateFactory.of(assignment.getStatus());

        assertThatThrownBy(() -> state.close(assignment))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void published_close_becomesClosed() {
        Assignment assignment = assignmentWithStatus(AssignmentStatus.PUBLISHED);
        AssignmentState state = AssignmentStateFactory.of(assignment.getStatus());

        state.close(assignment);

        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.CLOSED);
    }
}
