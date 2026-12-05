package edu.kuet.classsync.comment.strategy;

import edu.kuet.classsync.comment.entity.CommentVisibility;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers the {@link CommentVisibility} strategy map for service injection. */
@Configuration
public class CommentVisibilityConfig {

    @Bean
    Map<CommentVisibility, CommentVisibilityStrategy> commentVisibilityStrategies(
            List<CommentVisibilityStrategy> strategies) {
        Map<CommentVisibility, CommentVisibilityStrategy> map = new EnumMap<>(CommentVisibility.class);
        for (CommentVisibilityStrategy strategy : strategies) {
            map.put(strategy.supported(), strategy);
        }
        return Map.copyOf(map);
    }
}
