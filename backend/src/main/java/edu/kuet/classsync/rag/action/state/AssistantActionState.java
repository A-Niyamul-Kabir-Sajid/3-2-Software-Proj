package edu.kuet.classsync.rag.action.state;

import edu.kuet.classsync.rag.action.ActionStatus;

public interface AssistantActionState {

    ActionStatus confirm();

    ActionStatus cancel();

    ActionStatus undo();
}
