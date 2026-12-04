package edu.kuet.classsync.rag.action;

import java.time.Instant;

public record AssistantActionSummary(
        Long id,
        String prompt,
        String commandType,
        ActionStatus status,
        Instant createdAt) { }
