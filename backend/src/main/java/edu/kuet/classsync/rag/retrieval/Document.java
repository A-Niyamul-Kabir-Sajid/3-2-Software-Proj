package edu.kuet.classsync.rag.retrieval;

/** Searchable class content with a reference back to its source. */
public record Document(SourceType sourceType, Long sourceId, String title, String text) {

    public enum SourceType {
        NOTICE, ASSIGNMENT, ROUTINE
    }
}
