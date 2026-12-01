package edu.kuet.classsync.assignment.strategy;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/** Sorts assignments by creation timestamp descending. */
@Component
public class NewestSort implements AssignmentSortStrategy {

    private static final Sort SORT = Sort.by(
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("id"));

    @Override
    public String key() {
        return "newest";
    }

    @Override
    public Sort sort() {
        return SORT;
    }
}
