package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.classroom.feed.ClassroomDtos.AuthorSummary;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SectionTag;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SubjectTag;
import java.time.Instant;
import java.util.List;

/** Classroom-scoped form representation including per-student status, tags, and cross-links. */
public record ClassroomFormResponse(
        Long id,
        String title,
        String description,
        String url,
        Instant deadline,
        boolean archived,
        AuthorSummary author,
        boolean submittedByMe,
        long submittedCount,
        List<SectionTag> sections,
        List<SubjectTag> subjects,
        String tagDisplay,
        List<ResolvedReferenceResponse> references,
        Instant createdAt) { }
