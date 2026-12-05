package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.subject.entity.Subject;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/** Formats section and subject tags uniformly (e.g. {@code Sections A + B · Subject 3200}, {@code No subject}). */
public final class TagFormatter {

    private TagFormatter() { }

    public static String format(Collection<ClassSection> sections, Collection<Subject> subjects) {
        String sectionPart;
        if (sections == null || sections.isEmpty()) {
            sectionPart = "All sections";
        } else {
            List<String> names = sections.stream()
                    .map(ClassSection::getName)
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
            sectionPart = (names.size() == 1 ? "Section " : "Sections ") + String.join(" + ", names);
        }

        String subjectPart;
        if (subjects == null || subjects.isEmpty()) {
            subjectPart = "No subject";
        } else {
            List<String> codes = subjects.stream()
                    .map(Subject::getCode)
                    .sorted(Comparator.comparing(s -> s.toUpperCase()))
                    .toList();
            subjectPart = (codes.size() == 1 ? "Subject " : "Subjects ") + String.join(" + ", codes);
        }

        return sectionPart + " · " + subjectPart;
    }
}
