package edu.kuet.classsync.common.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class BusinessMetrics {

    private final Counter noticesCreated;
    private final Counter assignmentsCompleted;
    private final Counter chatMessages;

    public BusinessMetrics(MeterRegistry meterRegistry) {
        noticesCreated = Counter.builder("classsync_notices_created")
                .description("Notices successfully created")
                .register(meterRegistry);
        assignmentsCompleted = Counter.builder("classsync_assignments_completed")
                .description("Assignments successfully marked complete")
                .register(meterRegistry);
        chatMessages = Counter.builder("classsync_chat_messages")
                .description("Chat messages successfully sent")
                .register(meterRegistry);
    }

    public void noticeCreated() { noticesCreated.increment(); }

    public void assignmentCompleted() { assignmentsCompleted.increment(); }

    public void chatMessageSent() { chatMessages.increment(); }
}
