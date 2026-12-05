package edu.kuet.classsync.classroom.feed;

import jakarta.validation.constraints.NotNull;

/** Request payload to link one classroom post to another target post inside the same classroom. */
public record PostReferenceRequest(
        @NotNull FeedItemType sourceType,
        @NotNull Long sourceId,
        @NotNull FeedItemType targetType,
        @NotNull Long targetId) { }
