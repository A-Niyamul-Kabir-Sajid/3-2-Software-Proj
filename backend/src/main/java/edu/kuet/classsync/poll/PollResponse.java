package edu.kuet.classsync.poll;

import edu.kuet.classsync.classroom.feed.ClassroomDtos.AuthorSummary;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SectionTag;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SubjectTag;
import edu.kuet.classsync.classroom.feed.ResolvedReferenceResponse;
import java.time.Instant;
import java.util.List;

/** Classroom poll view enforcing identity anonymity and result-visibility timing per caller. */
public record PollResponse(
        Long id,
        String question,
        PollIdentityMode identityMode,
        PollResultVisibility resultVisibility,
        PollStatus status,
        AuthorSummary author,
        boolean hasVoted,
        boolean resultsVisible,
        Long totalVotes,
        List<PollOptionResponse> options,
        List<SectionTag> sections,
        List<SubjectTag> subjects,
        String tagDisplay,
        List<ResolvedReferenceResponse> references,
        Instant createdAt) { }
