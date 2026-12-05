package edu.kuet.classsync.poll;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Request payload to publish a classroom poll with locked voter-identity and result-timing settings. */
public record PollCreateRequest(
        @NotBlank @Size(max = 300) String question,
        @NotEmpty @Size(min = 2, max = 10) List<@NotBlank @Size(max = 200) String> options,
        @NotNull PollIdentityMode identityMode,
        @NotNull PollResultVisibility resultVisibility,
        List<Long> sectionIds,
        List<Long> subjectIds) { }
