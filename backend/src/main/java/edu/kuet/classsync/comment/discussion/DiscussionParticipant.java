package edu.kuet.classsync.comment.discussion;

import edu.kuet.classsync.user.entity.RoleName;

/** Classroom member eligible to participate in or read an assignment discussion thread. */
public record DiscussionParticipant(
        Long id,
        String name,
        RoleName role,
        boolean assignmentAuthor,
        boolean self) { }
