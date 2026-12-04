package edu.kuet.classsync.rag.dto;

import edu.kuet.classsync.rag.retrieval.Document.SourceType;

public record AssistantSource(SourceType type, Long id, String title) { }
