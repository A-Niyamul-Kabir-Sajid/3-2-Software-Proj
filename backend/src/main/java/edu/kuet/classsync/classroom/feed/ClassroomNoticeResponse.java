package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.classroom.feed.ClassroomDtos.AuthorSummary;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SectionTag;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SubjectTag;
import java.time.Instant;
import java.util.List;

/** Classroom-scoped notice response preserving compatibility fields plus E12 tags and typed links. */
public record ClassroomNoticeResponse(
        Long id,
        String title,
        String body,
        boolean pinned,
        boolean archived,
        AuthorSummary author,
        List<SectionTag> sections,
        List<SubjectTag> subjects,
        String tagDisplay,
        List<ResolvedReferenceResponse> references,
        Instant createdAt,
        Instant updatedAt) { }
