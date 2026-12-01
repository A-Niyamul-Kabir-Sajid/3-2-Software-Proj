package edu.kuet.classsync.assignment.state;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.common.exception.BadRequestException;

/** Draft assignment state: editable, hidden from students, transitions to PUBLISHED. */
public final class DraftState implements AssignmentState {

    @Override
    public void publish(Assignment assignment) {
        assignment.setStatus(AssignmentStatus.PUBLISHED);
    }

    @Override
    public void close(Assignment assignment) {
        throw new BadRequestException("Draft assignment cannot be closed before publishing");
    }

    @Override
    public void edit(Assignment assignment) {
        // Draft assignments may be freely edited.
    }

    @Override
    public boolean visibleToStudents() {
        return false;
    }
}
