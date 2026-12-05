package edu.kuet.classsync.assignment.strategy;

import org.springframework.data.domain.Sort;

/** Strategy pattern for sorting assignment listings. */
public interface AssignmentSortStrategy {

    String key();

    Sort sort();
}
