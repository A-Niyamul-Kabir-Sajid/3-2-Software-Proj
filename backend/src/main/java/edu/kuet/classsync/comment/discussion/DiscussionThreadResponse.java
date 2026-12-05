package edu.kuet.classsync.comment.discussion;

import java.util.List;

/** Root discussion payload for one classroom assignment, already filtered for the caller. */
public record DiscussionThreadResponse(
        Long assignmentId,
        Long assignmentAuthorId,
        int totalVisibleCount,
        List<ClassroomCommentResponse> comments) { }
