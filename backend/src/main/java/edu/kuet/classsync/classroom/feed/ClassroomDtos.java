package edu.kuet.classsync.classroom.feed;

/** Shared summary records for sections, subjects, and authors in classroom feed/poll DTOs. */
public final class ClassroomDtos {

    private ClassroomDtos() { }

    public record AuthorSummary(Long id, String name) { }

    public record SectionTag(Long id, String name) { }

    public record SubjectTag(Long id, String code, String title) { }

    public record AttachmentSummary(Long id, String name, String url) { }
}
