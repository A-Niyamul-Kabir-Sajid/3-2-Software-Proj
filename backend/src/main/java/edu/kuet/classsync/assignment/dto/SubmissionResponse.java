package edu.kuet.classsync.assignment.dto;

import java.time.Instant;

/** Public representation of a student's assignment completion record. */
public record SubmissionResponse(StudentSummary student, Instant completedAt) {

    public record StudentSummary(Long id, String name) { }
}
