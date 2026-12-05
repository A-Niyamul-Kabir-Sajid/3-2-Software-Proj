package edu.kuet.classsync.chat.mapper;

import edu.kuet.classsync.chat.dto.ChatMessageResponse;
import edu.kuet.classsync.chat.entity.ChatMessage;

public final class ChatMapper {

    private ChatMapper() { }

    public static ChatMessageResponse toResponse(ChatMessage message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getClassroom() == null ? null : message.getClassroom().getId(),
                new ChatMessageResponse.SenderSummary(
                        message.getSender().getId(),
                        message.getSender().getName()),
                message.isDeleted() ? "" : message.getContent(),
                message.getSentAt(),
                message.isDeleted(),
                message.getClientMessageId());
    }
}
