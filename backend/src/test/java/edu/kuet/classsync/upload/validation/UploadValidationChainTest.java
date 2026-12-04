package edu.kuet.classsync.upload.validation;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class UploadValidationChainTest {

    private final UploadValidationChain chain = new UploadValidationChain(1);

    private static User user(RoleName role) {
        User u = User.builder()
                .name("Tester")
                .email(role.name().toLowerCase() + "@kuet.ac.bd")
                .passwordHash("h")
                .role(new Role(role))
                .build();
        u.setId(1L);
        return u;
    }

    @Test
    void oversizedFile_isRejectedBySizeValidator() {
        byte[] twoMb = new byte[2 * 1024 * 1024];
        MockMultipartFile oversized = new MockMultipartFile("file", "big.pdf", "application/pdf", twoMb);

        assertThatThrownBy(() -> chain.validate(oversized, user(RoleName.TEACHER)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("1 MB");
    }

    @Test
    void studentUpload_isRejectedByRoleValidator() {
        MockMultipartFile validPdf = new MockMultipartFile("file", "notes.pdf", "application/pdf", "ok".getBytes());

        assertThatThrownBy(() -> chain.validate(validPdf, user(RoleName.STUDENT)))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void emptyFile_isRejectedByNotEmptyValidator() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]);

        assertThatThrownBy(() -> chain.validate(empty, user(RoleName.CR)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void disallowedContentType_isRejectedByContentTypeValidator() {
        MockMultipartFile exe = new MockMultipartFile(
                "file", "payload.exe", "application/x-msdownload", "mz".getBytes());

        assertThatThrownBy(() -> chain.validate(exe, user(RoleName.TEACHER)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void validPdfByTeacher_passesChain() {
        MockMultipartFile validPdf = new MockMultipartFile("file", "syllabus.pdf", "application/pdf", "pdf".getBytes());

        assertThatCode(() -> chain.validate(validPdf, user(RoleName.TEACHER)))
                .doesNotThrowAnyException();
    }
}
