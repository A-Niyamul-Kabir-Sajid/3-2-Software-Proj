package edu.kuet.classsync.assignment.state;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.common.exception.BadRequestException;

/** Archived state: read-only for author, hidden from students, cannot be published, closed, or edited. */
public class ArchivedState implements AssignmentState {

    @Override
    public void publish(Assignment assignment) {
        throw new BadRequestException("Assignment is archived");
    }

    @Override
    public void close(Assignment assignment) {
        throw new BadRequestException("Assignment is archived");
    }

    @Override
    public void edit(Assignment assignment) {
        throw new BadRequestException("Assignment is archived");
    }

    @Override
    public boolean visibleToStudents() {
        return false;
    }
}
