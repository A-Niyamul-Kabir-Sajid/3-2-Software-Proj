package edu.kuet.classsync.assignment.state;

import edu.kuet.classsync.assignment.entity.Assignment;

/** State pattern contract for {@link Assignment} lifecycle transitions and visibility. */
public interface AssignmentState {

    void publish(Assignment assignment);

    void close(Assignment assignment);

    void edit(Assignment assignment);

    boolean visibleToStudents();
}
