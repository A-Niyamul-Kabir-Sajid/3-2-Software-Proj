package edu.kuet.classsync.form.mapper;

import edu.kuet.classsync.form.dto.ClassFormResponse;
import edu.kuet.classsync.form.dto.ClassFormResponse.AuthorSummary;
import edu.kuet.classsync.form.dto.FormSubmissionResponse;
import edu.kuet.classsync.form.dto.FormSubmissionResponse.StudentSummary;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.form.entity.FormResponse;

public final class FormMapper {

    private FormMapper() { }

    public static ClassFormResponse toResponse(ClassForm form, boolean submittedByMe, long submittedCount) {
        return new ClassFormResponse(
                form.getId(),
                form.getTitle(),
                form.getDescription(),
                form.getUrl(),
                form.getDeadline(),
                new AuthorSummary(form.getAuthor().getId(), form.getAuthor().getName()),
                submittedByMe,
                submittedCount,
                form.getCreatedAt());
    }

    public static FormSubmissionResponse toSubmissionResponse(FormResponse response) {
        return new FormSubmissionResponse(
                response.getForm().getId(),
                new StudentSummary(response.getStudent().getId(), response.getStudent().getName()),
                response.getSubmittedAt());
    }
}
