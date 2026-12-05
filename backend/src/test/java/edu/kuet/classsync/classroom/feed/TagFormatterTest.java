package edu.kuet.classsync.classroom.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.subject.entity.Subject;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TagFormatterTest {

    @Test
    void format_twoSectionsAndOneSubject_matchesSpec() {
        ClassSection a = mockSection("A");
        ClassSection b = mockSection("B");
        Subject se = new Subject("3200", "Software Engg", Set.of());

        assertThat(TagFormatter.format(List.of(b, a), List.of(se)))
                .isEqualTo("Sections A + B · Subject 3200");
    }

    @Test
    void format_singleSectionAndEmptySubjects_displaysNoSubject() {
        ClassSection a = mockSection("A");

        assertThat(TagFormatter.format(List.of(a), List.of()))
                .isEqualTo("Section A · No subject");
    }

    @Test
    void format_allSectionsAndMultipleSubjects() {
        Subject s1 = new Subject("3200", "SE", Set.of());
        Subject s2 = new Subject("3201", "DBMS", Set.of());

        assertThat(TagFormatter.format(List.of(), List.of(s2, s1)))
                .isEqualTo("All sections · Subjects 3200 + 3201");
    }

    private static ClassSection mockSection(String name) {
        ClassSection section = mock(ClassSection.class);
        given(section.getName()).willReturn(name);
        return section;
    }
}
