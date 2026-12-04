package edu.kuet.classsync.form.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.form.dto.FormRequest;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.form.repository.FormResponseRepository;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FormServiceTest {

    @Mock ClassFormRepository formRepository;
    @Mock FormResponseRepository responseRepository;
    @Mock CurrentUserProvider currentUser;
    @InjectMocks FormService service;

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

    @Test
    void submit_afterDeadline_throwsBadRequest() {
        User cr = user(1L, RoleName.CR);
        User student = user(2L, RoleName.STUDENT);
        ClassForm expired = new ClassForm(
                "Tour Form", "Expired", "https://forms.example/1",
                Instant.now().minus(1, ChronoUnit.HOURS), cr);
        expired.setId(10L);

        given(currentUser.get()).willReturn(student);
        given(formRepository.findById(10L)).willReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.submit(10L))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Form deadline has passed");
        verify(responseRepository, never()).save(any());
    }

    @Test
    void submit_twice_throwsConflict() {
        User cr = user(1L, RoleName.CR);
        User student = user(2L, RoleName.STUDENT);
        ClassForm openForm = new ClassForm(
                "Survey", "Desc", "https://forms.example/2",
                Instant.now().plus(2, ChronoUnit.DAYS), cr);
        openForm.setId(11L);

        given(currentUser.get()).willReturn(student);
        given(formRepository.findById(11L)).willReturn(Optional.of(openForm));
        given(responseRepository.existsByFormIdAndStudentId(11L, 2L)).willReturn(true);

        assertThatThrownBy(() -> service.submit(11L))
                .isInstanceOf(ConflictException.class);
        verify(responseRepository, never()).save(any());
    }

    @Test
    void update_byNonAuthor_throwsForbidden() {
        User author = user(1L, RoleName.CR);
        User otherTeacher = user(3L, RoleName.TEACHER);
        ClassForm form = new ClassForm("Form", "Desc", "https://forms.example/3", null, author);
        form.setId(12L);

        given(currentUser.get()).willReturn(otherTeacher);
        given(formRepository.findById(12L)).willReturn(Optional.of(form));

        assertThatThrownBy(() -> service.update(12L, new FormRequest("Hijack", null, "https://x", null)))
                .isInstanceOf(ForbiddenOperationException.class);
    }
}
