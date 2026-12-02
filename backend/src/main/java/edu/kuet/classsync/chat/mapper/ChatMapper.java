package edu.kuet.classsync.chat.mapper;

import edu.kuet.classsync.chat.dto.ChatMessageResponse;
import edu.kuet.classsync.chat.dto.ChatMessageResponse.SenderSummary;
import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;

public final class ChatMapper {

    private ChatMapper() { }

    public static ChatMessageResponse toResponse(ChatMessage message) {
        User sender = message.getSender();
        String role = firstRole(sender);
        return new ChatMessageResponse(
                message.getId(),
                new SenderSummary(sender.getId(), sender.getName(), role),
                message.getContent(),
                message.getSentAt());
    }

    private static String firstRole(User user) {
        List<RoleName> priority = List.of(RoleName.ADMIN, RoleName.CR, RoleName.TEACHER, RoleName.STUDENT);
        return priority.stream()
                .filter(user::hasRole)
                .map(Enum::name)
                .findFirst()
                .orElse("STUDENT");
    }
}
