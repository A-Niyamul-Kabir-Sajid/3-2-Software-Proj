package edu.kuet.classsync.rag.dto;

import java.util.List;

public record AssistantReply(Type type, String message, List<AssistantSource> sources, Object action) {

    public AssistantReply {
        sources = List.copyOf(sources);
    }

    public enum Type {
        ANSWER, CLARIFY, CONFIRM
    }
}
