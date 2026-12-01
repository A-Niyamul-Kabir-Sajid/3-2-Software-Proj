package edu.kuet.classsync.common.pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PostFactoryTest {

    private final PostFactory factory = new PostFactory();

    private static User teacher() {
        User u = User.builder()
                .name("Dr. Rahman")
                .email("rahman@kuet.ac.bd")
                .passwordHash("h")
                .role(new Role(RoleName.TEACHER))
                .build();
        u.setId(1L);
        return u;
    }

    @Test
    void create_assignmentType_returnsAssignmentEntity() {
        User author = teacher();
        Subject subject = new Subject("CSE 3201", "Software Engineering", Set.of());
        Instant due = Instant.parse("2026-12-10T18:00:00Z");
        PostDraft draft = new PostDraft("Lab 1", "Implement patterns", false, subject, due, "https://example.com", null);

        BaseEntity created = factory.create(PostType.ASSIGNMENT, draft, author);

        assertThat(created).isInstanceOf(Assignment.class);
        Assignment assignment = (Assignment) created;
        assertThat(assignment.getTitle()).isEqualTo("Lab 1");
        assertThat(assignment.getDescription()).isEqualTo("Implement patterns");
        assertThat(assignment.getSubject()).isSameAs(subject);
        assertThat(assignment.getAuthor()).isSameAs(author);
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.DRAFT);
    }

    @Test
    void create_noticeAndFormTypes_returnMatchingEntities() {
        User author = teacher();
        Instant deadline = Instant.parse("2026-12-12T12:00:00Z");

        BaseEntity notice = factory.create(
                PostType.NOTICE,
                new PostDraft("Midterm", "Hall 2", true, null, null, null, null),
                author);
        BaseEntity form = factory.create(
                PostType.FORM,
                new PostDraft("Tour Form", "Fill soon", false, null, deadline, "https://forms.example/1", null),
                author);

        assertThat(notice).isInstanceOf(Notice.class);
        assertThat(((Notice) notice).isPinned()).isTrue();
        assertThat(form).isInstanceOf(ClassForm.class);
        assertThat(((ClassForm) form).getUrl()).isEqualTo("https://forms.example/1");
    }

    @Test
    void create_nullType_throwsBadRequest() {
        PostDraft draft = new PostDraft("Title", "Body", false, null, null, null, null);

        assertThatThrownBy(() -> factory.create(null, draft, teacher()))
                .isInstanceOf(BadRequestException.class);
    }
}
