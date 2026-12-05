package edu.kuet.classsync.chat.dto;

import java.time.Instant;

public record ChatMessageResponse(
        Long id,
        Long classroomId,
        SenderSummary sender,
        String content,
        Instant sentAt,
        boolean deleted,
        String clientMessageId) {

    public record SenderSummary(Long id, String name) { }
}
