package edu.kuet.classsync.form.dto;

import java.time.Instant;

/** Public representation of a class form with per-user submission status. */
public record ClassFormResponse(
        Long id,
        String title,
        String description,
        String url,
        Instant deadline,
        AuthorSummary author,
        boolean submittedByMe,
        long submittedCount,
        Instant createdAt) {

    public record AuthorSummary(Long id, String name) { }
}
