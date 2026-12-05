package edu.kuet.classsync.common.event;

/** Legacy E4 domain event for global content publication broadcasts. */
public record ContentPublishedEvent(
        ContentType type,
        Long id,
        String title,
        String authorName) {

    public enum ContentType {
        NOTICE, ASSIGNMENT, FORM
    }
}
