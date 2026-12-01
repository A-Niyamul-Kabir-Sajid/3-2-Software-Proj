package edu.kuet.classsync.assignment.mapper;

import edu.kuet.classsync.assignment.dto.AssignmentResponse;
import edu.kuet.classsync.assignment.dto.AssignmentResponse.AttachmentSummary;
import edu.kuet.classsync.assignment.dto.AssignmentResponse.AuthorSummary;
import edu.kuet.classsync.assignment.dto.AssignmentResponse.SubjectSummary;
import edu.kuet.classsync.assignment.dto.SubmissionResponse;
import edu.kuet.classsync.assignment.dto.SubmissionResponse.StudentSummary;
import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.Submission;
import edu.kuet.classsync.upload.entity.Attachment;

public final class AssignmentMapper {

    private AssignmentMapper() { }

    public static AssignmentResponse toResponse(Assignment assignment, boolean completedByMe, long completedCount) {
        Attachment att = assignment.getAttachment();
        AttachmentSummary attachmentSummary = att == null
                ? null
                : new AttachmentSummary(att.getId(), att.getOriginalName(), "/api/v1/files/" + att.getId());
        return new AssignmentResponse(
                assignment.getId(),
                assignment.getTitle(),
                assignment.getDescription(),
                new SubjectSummary(assignment.getSubject().getId(), assignment.getSubject().getCode()),
                new AuthorSummary(assignment.getAuthor().getId(), assignment.getAuthor().getName()),
                assignment.getDueAt(),
                assignment.getLink(),
                attachmentSummary,
                assignment.getStatus(),
                completedByMe,
                completedCount);
    }

    public static SubmissionResponse toSubmissionResponse(Submission submission) {
        return new SubmissionResponse(
                new StudentSummary(submission.getStudent().getId(), submission.getStudent().getName()),
                submission.getCompletedAt());
    }
}
