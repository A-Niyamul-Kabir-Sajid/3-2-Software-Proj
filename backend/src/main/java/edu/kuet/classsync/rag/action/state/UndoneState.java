package edu.kuet.classsync.rag.action.state;

import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.rag.action.ActionStatus;

public class UndoneState implements AssistantActionState {

    @Override public ActionStatus confirm() { throw conflict(); }
    @Override public ActionStatus cancel() { throw conflict(); }
    @Override public ActionStatus undo() { throw conflict(); }

    private static ConflictException conflict() {
        return new ConflictException("Undone actions cannot be changed");
    }
}
