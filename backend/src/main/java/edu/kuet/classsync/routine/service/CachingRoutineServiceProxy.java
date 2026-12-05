package edu.kuet.classsync.routine.service;

import edu.kuet.classsync.routine.dto.RoutineResponse;
import edu.kuet.classsync.routine.dto.SectionRoutineResponse;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/** Proxy pattern: caches legacy weekly routine and section+week routine views until invalidated. */
@Service
@Primary
public class CachingRoutineServiceProxy implements RoutineQueryService {

    public record SectionCacheKey(Long roomId, Long sectionId, LocalDate weekStart) { }

    private final RoutineQueryService delegate;
    private RoutineResponse cached;
    private final Map<SectionCacheKey, SectionRoutineResponse> sectionCache = new ConcurrentHashMap<>();

    public CachingRoutineServiceProxy(@Qualifier("routineQueryServiceImpl") RoutineQueryService delegate) {
        this.delegate = delegate;
    }

    @Override
    public synchronized RoutineResponse getWeek() {
        if (cached == null) {
            cached = delegate.getWeek();
        }
        return cached;
    }

    public synchronized void invalidate() {
        cached = null;
    }

    public SectionRoutineResponse getSectionWeek(Long roomId, Long sectionId, LocalDate weekStart,
                                                 Supplier<SectionRoutineResponse> loader) {
        SectionCacheKey key = new SectionCacheKey(roomId, sectionId, weekStart);
        return sectionCache.computeIfAbsent(key, ignored -> loader.get());
    }

    public void invalidateSection(Long roomId, Long sectionId) {
        sectionCache.keySet().removeIf(k -> Objects.equals(k.roomId(), roomId)
                && Objects.equals(k.sectionId(), sectionId));
    }

    public void invalidateRoom(Long roomId) {
        sectionCache.keySet().removeIf(k -> Objects.equals(k.roomId(), roomId));
    }
}
