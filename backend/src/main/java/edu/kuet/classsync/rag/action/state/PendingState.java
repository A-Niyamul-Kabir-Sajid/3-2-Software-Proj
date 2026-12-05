package edu.kuet.classsync.rag.action.state;

import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.rag.action.ActionStatus;

public class PendingState implements AssistantActionState {

    @Override public ActionStatus confirm() { return ActionStatus.APPLIED; }
    @Override public ActionStatus cancel() { return ActionStatus.CANCELLED; }

    @Override
    public ActionStatus undo() {
        throw new ConflictException("Only applied actions can be undone");
    }
}
