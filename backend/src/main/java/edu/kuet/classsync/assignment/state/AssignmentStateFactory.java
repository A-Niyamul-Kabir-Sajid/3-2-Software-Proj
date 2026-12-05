package edu.kuet.classsync.assignment.state;

import edu.kuet.classsync.assignment.entity.AssignmentStatus;

/** Resolves the {@link AssignmentState} corresponding to an {@link AssignmentStatus}. */
public final class AssignmentStateFactory {

    private static final AssignmentState DRAFT = new DraftState();
    private static final AssignmentState PUBLISHED = new PublishedState();
    private static final AssignmentState CLOSED = new ClosedState();
    private static final AssignmentState ARCHIVED = new ArchivedState();

    private AssignmentStateFactory() { }

    public static AssignmentState of(AssignmentStatus status) {
        return switch (status) {
            case DRAFT -> DRAFT;
            case PUBLISHED -> PUBLISHED;
            case CLOSED -> CLOSED;
            case ARCHIVED -> ARCHIVED;
        };
    }
}
