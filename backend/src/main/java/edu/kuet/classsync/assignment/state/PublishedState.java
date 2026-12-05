package edu.kuet.classsync.assignment.state;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.common.exception.BadRequestException;

/** Published assignment state: visible to students, editable, transitions to CLOSED. */
public final class PublishedState implements AssignmentState {

    @Override
    public void publish(Assignment assignment) {
        throw new BadRequestException("Assignment is already published");
    }

    @Override
    public void close(Assignment assignment) {
        assignment.setStatus(AssignmentStatus.CLOSED);
    }

    @Override
    public void edit(Assignment assignment) {
        // Published assignments may still be updated until closed.
    }

    @Override
    public boolean visibleToStudents() {
        return true;
    }
}
