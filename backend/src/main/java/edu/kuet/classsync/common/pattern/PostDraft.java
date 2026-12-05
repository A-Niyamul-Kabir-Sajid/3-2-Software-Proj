package edu.kuet.classsync.common.pattern;

import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.upload.entity.Attachment;
import java.time.Instant;

/** Input fields used by {@link PostFactory} to construct a post entity. */
public record PostDraft(
        String title,
        String body,
        boolean pinned,
        Subject subject,
        Instant dueAt,
        String link,
        Attachment attachment) { }
