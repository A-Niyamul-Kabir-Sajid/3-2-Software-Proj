package edu.kuet.classsync.poll;

import edu.kuet.classsync.classroom.feed.ClassroomDtos.AuthorSummary;
import java.util.List;

/** Option view within a {@link PollResponse}; counts/voters are withheld as {@code null} when hidden. */
public record PollOptionResponse(
        Long id,
        String label,
        int sortOrder,
        Long voteCount,
        Double percentage,
        List<AuthorSummary> voters) { }
