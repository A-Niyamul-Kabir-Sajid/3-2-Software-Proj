package edu.kuet.classsync.rag.classroom;

import edu.kuet.classsync.classroom.notification.ClassroomNotificationResponse;
import edu.kuet.classsync.rag.action.ActionStatus;
import edu.kuet.classsync.rag.dto.AssistantReply;
import edu.kuet.classsync.rag.dto.AssistantSource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Request/response records for E14 classroom-scoped AI assistant workflows. */
public final class ClassroomAssistantDtos {

    private ClassroomAssistantDtos() { }

    public record ChatTurn(
            String role,
            String content) { }

    public record ClassroomAskRequest(
            @NotBlank(message = "Prompt is required")
            @Size(max = 2000, message = "Prompt must be at most 2000 characters")
            String prompt,
            String timeZone,
            List<ChatTurn> history) {

        public ClassroomAskRequest(String prompt, String timeZone) {
            this(prompt, timeZone, List.of());
        }
    }

    public record ConfirmActionRequest(String previewHash) { }

    public record ClassroomActionPreview(
            Long actionId,
            String commandType,
            String scope,
            String summary,
            String previewHash,
            String timeZone,
            Object before,
            Object after,
            List<String> warnings,
            String audienceSummary,
            ActionStatus status,
            long revision) { }

    public record ClassroomAssistantReply(
            AssistantReply.Type type,
            String message,
            List<AssistantSource> sources,
            ClassroomActionPreview action) { }

    public record ClassroomActionTransitionResponse(
            Long actionId,
            ActionStatus status,
            long revision,
            boolean idempotent,
            Object result,
            ClassroomNotificationResponse notification,
            String message) { }

    public record ClassroomActionSummary(
            Long id,
            String prompt,
            String commandType,
            ActionStatus status,
            String previewHash,
            long revision,
            Instant createdAt) { }
}
