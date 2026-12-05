package edu.kuet.classsync.assignment.strategy;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/** Sorts assignments alphabetically by subject code, then due date. */
@Component
public class SubjectSort implements AssignmentSortStrategy {

    private static final Sort SORT = Sort.by(
            Sort.Order.asc("subject.code"),
            Sort.Order.asc("dueAt").nullsLast(),
            Sort.Order.desc("id"));

    @Override
    public String key() {
        return "subject";
    }

    @Override
    public Sort sort() {
        return SORT;
    }
}
