package edu.kuet.classsync.comment.discussion;

import edu.kuet.classsync.user.entity.RoleName;

/** Lightweight participant summary exposed in threaded discussion responses. */
public record ParticipantSummary(Long id, String name, RoleName role) { }
