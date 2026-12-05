package edu.kuet.classsync.common.pattern;

import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.form.entity.ClassForm;
import edu.kuet.classsync.notice.entity.Notice;
import edu.kuet.classsync.user.entity.User;
import org.springframework.stereotype.Component;

/** Factory Method: creates the concrete post entity for a given {@link PostType}. */
@Component
public class PostFactory {

    public BaseEntity create(PostType type, PostDraft draft, User author) {
        if (type == null) {
            throw new BadRequestException("Post type is required");
        }
        return switch (type) {
            case NOTICE -> new Notice(
                    draft.title(),
                    draft.body() == null ? "" : draft.body(),
                    draft.pinned(),
                    author);
            case ASSIGNMENT -> Assignment.builder()
                    .title(draft.title())
                    .description(draft.body())
                    .subject(draft.subject())
                    .author(author)
                    .dueAt(draft.dueAt())
                    .link(draft.link())
                    .attachment(draft.attachment())
                    .build();
            case FORM -> new ClassForm(
                    draft.title(),
                    draft.body(),
                    draft.link() == null ? "" : draft.link(),
                    draft.dueAt(),
                    author);
        };
    }
}
