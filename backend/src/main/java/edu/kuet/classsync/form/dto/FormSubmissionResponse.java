package edu.kuet.classsync.form.dto;

import java.time.Instant;

/** Public representation of a student's form submission record. */
public record FormSubmissionResponse(Long formId, StudentSummary student, Instant submittedAt) {

    public record StudentSummary(Long id, String name) { }
}
