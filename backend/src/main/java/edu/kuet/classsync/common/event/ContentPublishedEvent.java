package edu.kuet.classsync.common.event;

public record ContentPublishedEvent(
        ContentType type,
        Long id,
        String title,
        String authorName) {

    public enum ContentType {
        NOTICE, ASSIGNMENT, FORM
    }
}
