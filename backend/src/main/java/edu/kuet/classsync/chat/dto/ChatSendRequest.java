package edu.kuet.classsync.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatSendRequest(
        @NotBlank(message = "Chat message must not be blank")
        @Size(max = 2000, message = "Chat message must not exceed 2000 characters")
        String content,
        @Size(max = 96)
        String clientMessageId) {

    public ChatSendRequest(String content) {
        this(content, null);
    }
}
