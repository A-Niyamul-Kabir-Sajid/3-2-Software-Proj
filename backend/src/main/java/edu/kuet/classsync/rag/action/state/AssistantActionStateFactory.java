package edu.kuet.classsync.rag.action.state;

import edu.kuet.classsync.rag.action.ActionStatus;

public final class AssistantActionStateFactory {

    private AssistantActionStateFactory() { }

    public static AssistantActionState from(ActionStatus status) {
        return switch (status) {
            case PENDING -> new PendingState();
            case APPLIED -> new AppliedState();
            case CANCELLED -> new CancelledState();
            case UNDONE -> new UndoneState();
        };
    }
}
