package edu.kuet.classsync.chat.dto;

import java.time.Instant;

public record ChatMessageResponse(
        Long id,
        SenderSummary sender,
        String content,
        Instant sentAt) {

    public record SenderSummary(Long id, String name, String role) { }
}
