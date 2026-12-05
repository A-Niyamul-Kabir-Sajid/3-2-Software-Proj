package edu.kuet.classsync.assignment.strategy;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Registry mapping {@code sort} query parameter keys to {@link AssignmentSortStrategy} beans. */
@Component
public class AssignmentSortRegistry {

    private final Map<String, AssignmentSortStrategy> strategies;
    private final AssignmentSortStrategy defaultStrategy;

    public AssignmentSortRegistry(List<AssignmentSortStrategy> strategyList) {
        this.strategies = strategyList.stream()
                .collect(Collectors.toMap(
                        s -> s.key().toLowerCase(Locale.ROOT),
                        Function.identity()));
        this.defaultStrategy = this.strategies.getOrDefault("due", strategyList.get(0));
    }

    public AssignmentSortStrategy resolve(String key) {
        if (key == null || key.isBlank()) {
            return defaultStrategy;
        }
        return strategies.getOrDefault(key.trim().toLowerCase(Locale.ROOT), defaultStrategy);
    }
}
