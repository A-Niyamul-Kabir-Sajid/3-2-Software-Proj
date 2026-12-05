package edu.kuet.classsync.classroom.feed;

/**
 * Typed link attached to a classroom item. When the target is archived, an inaccessible draft,
 * or missing, {@code accessible} is {@code false} and {@code targetTitle} is withheld ({@code null}).
 */
public record ResolvedReferenceResponse(
        Long id,
        FeedItemType targetType,
        Long targetId,
        boolean accessible,
        String targetTitle,
        String unavailableReason) { }
