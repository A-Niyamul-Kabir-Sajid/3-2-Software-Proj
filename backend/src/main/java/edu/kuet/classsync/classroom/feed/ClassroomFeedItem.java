package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.classroom.feed.ClassroomDtos.AttachmentSummary;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.AuthorSummary;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SectionTag;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SubjectTag;
import edu.kuet.classsync.poll.PollResponse;
import java.time.Instant;
import java.util.List;

/** Unified item in the shared classroom feed (one entry per post across tagged sections). */
public record ClassroomFeedItem(
        FeedItemType type,
        Long id,
        String title,
        String summary,
        String status,
        boolean pinned,
        boolean archived,
        AuthorSummary author,
        Instant dueAtOrDeadline,
        Instant createdAt,
        String link,
        AttachmentSummary attachment,
        boolean completedOrSubmittedByMe,
        long completionCount,
        long visibleCommentCount,
        List<SectionTag> sections,
        List<SubjectTag> subjects,
        String tagDisplay,
        List<ResolvedReferenceResponse> references,
        PollResponse poll) { }
