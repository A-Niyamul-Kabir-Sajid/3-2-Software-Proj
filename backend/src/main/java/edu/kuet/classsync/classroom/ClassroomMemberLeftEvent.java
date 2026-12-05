package edu.kuet.classsync.classroom;

/** Published when a classroom member leaves or is removed from a classroom. */
public record ClassroomMemberLeftEvent(Long roomId, Long userId) {}
