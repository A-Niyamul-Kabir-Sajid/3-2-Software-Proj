package edu.kuet.classsync.common.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Custom Micrometer counters exposed to Prometheus for ClassSync domain activity.
 *
 * <p>Note: Prometheus Client 1.x / OpenMetrics reserves the {@code _created} suffix for counter
 * creation timestamps, so {@code classsync_notices_created} is exported on
 * {@code /actuator/prometheus} as {@code classsync_notices_total}.
 */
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

    public void noticeCreated() {
        noticesCreated.increment();
    }

    public void assignmentCompleted() {
        assignmentsCompleted.increment();
    }

    public void chatMessageSent() {
        chatMessages.increment();
    }
}
