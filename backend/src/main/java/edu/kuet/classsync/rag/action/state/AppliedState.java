package edu.kuet.classsync.rag.action.state;

import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.rag.action.ActionStatus;

public class AppliedState implements AssistantActionState {

    @Override
    public ActionStatus confirm() {
        throw new ConflictException("Action is already applied");
    }

    @Override
    public ActionStatus cancel() {
        throw new ConflictException("Applied actions cannot be cancelled");
    }

    @Override public ActionStatus undo() { return ActionStatus.UNDONE; }
}
