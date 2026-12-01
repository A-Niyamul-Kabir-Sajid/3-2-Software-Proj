package edu.kuet.classsync.assignment.strategy;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/** Sorts assignments by earliest due date first (null deadlines last). */
@Component
public class DueDateSort implements AssignmentSortStrategy {

    private static final Sort SORT = Sort.by(
            Sort.Order.asc("dueAt").nullsLast(),
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("id"));

    @Override
    public String key() {
        return "due";
    }

    @Override
    public Sort sort() {
        return SORT;
    }
}
