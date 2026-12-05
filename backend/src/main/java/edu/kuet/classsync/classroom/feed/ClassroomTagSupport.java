package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.AuthorSummary;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SectionTag;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.SubjectTag;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.user.entity.User;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Shared helpers to resolve, filter, and map section and subject tags inside a classroom. */
@Component
public class ClassroomTagSupport {

    private final ClassroomService classrooms;
    private final SubjectRepository subjectRepository;

    public ClassroomTagSupport(ClassroomService classrooms, SubjectRepository subjectRepository) {
        this.classrooms = classrooms;
        this.subjectRepository = subjectRepository;
    }

    public Set<ClassSection> resolveSections(Long roomId, Collection<Long> sectionIds) {
        Set<ClassSection> resolved = new LinkedHashSet<>();
        if (sectionIds == null || sectionIds.isEmpty()) {
            return resolved;
        }
        for (Long id : sectionIds) {
            if (id != null) {
                resolved.add(classrooms.requireSection(roomId, id));
            }
        }
        return resolved;
    }

    public Set<Subject> resolveSubjects(Collection<Long> subjectIds) {
        Set<Subject> resolved = new LinkedHashSet<>();
        if (subjectIds == null || subjectIds.isEmpty()) {
            return resolved;
        }
        for (Long id : subjectIds) {
            if (id != null) {
                resolved.add(subjectRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Subject", id)));
            }
        }
        return resolved;
    }

    public static boolean matchesTags(Collection<ClassSection> sections, Collection<Subject> subjects,
                                      Long sectionId, Long subjectId, Boolean noSubject) {
        if (sectionId != null && sections != null && !sections.isEmpty()
                && sections.stream().noneMatch(s -> s.getId().equals(sectionId))) {
            return false;
        }
        if (Boolean.TRUE.equals(noSubject)) {
            return subjects == null || subjects.isEmpty();
        }
        if (subjectId != null) {
            return subjects != null && subjects.stream().anyMatch(s -> s.getId().equals(subjectId));
        }
        return true;
    }

    public static List<SectionTag> toSectionTags(Collection<ClassSection> sections) {
        if (sections == null || sections.isEmpty()) {
            return List.of();
        }
        return sections.stream()
                .sorted(Comparator.comparing(ClassSection::getName, String.CASE_INSENSITIVE_ORDER))
                .map(s -> new SectionTag(s.getId(), s.getName()))
                .toList();
    }

    public static List<SubjectTag> toSubjectTags(Collection<Subject> subjects) {
        if (subjects == null || subjects.isEmpty()) {
            return List.of();
        }
        return subjects.stream()
                .sorted(Comparator.comparing(Subject::getCode, String.CASE_INSENSITIVE_ORDER))
                .map(s -> new SubjectTag(s.getId(), s.getCode(), s.getTitle()))
                .toList();
    }

    public static AuthorSummary toAuthor(User user) {
        return new AuthorSummary(user.getId(), user.getName());
    }
}
