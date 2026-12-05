package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.assignment.entity.AssignmentStatus;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.AttachmentSummary;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.AuthorSummary;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SectionTag;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SubjectTag;
import java.time.Instant;
import java.util.List;

/** Classroom-scoped assignment representation including multi-section/subject tags and cross-links. */
public record ClassroomAssignmentResponse(
        Long id,
        String title,
        String description,
        AuthorSummary author,
        Instant dueAt,
        String link,
        AttachmentSummary attachment,
        AssignmentStatus status,
        boolean completedByMe,
        long completedCount,
        long visibleCommentCount,
        List<SectionTag> sections,
        List<SubjectTag> subjects,
        String tagDisplay,
        List<ResolvedReferenceResponse> references,
        Instant createdAt) { }
