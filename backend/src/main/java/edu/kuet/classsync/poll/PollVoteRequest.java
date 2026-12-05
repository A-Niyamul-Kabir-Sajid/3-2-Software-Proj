package edu.kuet.classsync.poll;

import jakarta.validation.constraints.NotNull;

/** Student vote payload specifying the chosen {@link PollOption} id. */
public record PollVoteRequest(@NotNull Long optionId) { }
