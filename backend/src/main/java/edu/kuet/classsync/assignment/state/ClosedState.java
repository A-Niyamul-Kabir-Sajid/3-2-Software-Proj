package edu.kuet.classsync.assignment.state;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.common.exception.BadRequestException;

/** Closed assignment state: visible to students, rejects further lifecycle or content changes. */
public final class ClosedState implements AssignmentState {

    @Override
    public void publish(Assignment assignment) {
        throw new BadRequestException("Assignment is closed");
    }

    @Override
    public void close(Assignment assignment) {
        throw new BadRequestException("Assignment is closed");
    }

    @Override
    public void edit(Assignment assignment) {
        throw new BadRequestException("Assignment is closed");
    }

    @Override
    public boolean visibleToStudents() {
        return true;
    }
}
