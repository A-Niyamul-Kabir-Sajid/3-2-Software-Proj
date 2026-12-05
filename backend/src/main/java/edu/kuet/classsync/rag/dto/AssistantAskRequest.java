package edu.kuet.classsync.rag.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssistantAskRequest(
        @NotBlank @Size(max = 2000) String prompt) { }
