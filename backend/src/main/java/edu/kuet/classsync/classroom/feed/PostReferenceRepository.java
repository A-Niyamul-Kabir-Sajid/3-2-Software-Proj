package edu.kuet.classsync.classroom.feed;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PostReferenceRepository extends JpaRepository<PostReference, Long> {

    List<PostReference> findByClassroomIdAndSourceTypeAndSourceIdOrderByIdAsc(
            Long classroomId, FeedItemType sourceType, Long sourceId);

    List<PostReference> findByClassroomIdOrderByIdAsc(Long classroomId);

    Optional<PostReference> findByIdAndClassroomId(Long id, Long classroomId);

    boolean existsByClassroomIdAndSourceTypeAndSourceIdAndTargetTypeAndTargetId(
            Long classroomId, FeedItemType sourceType, Long sourceId, FeedItemType targetType, Long targetId);

    void deleteByClassroomIdAndSourceTypeAndSourceId(Long classroomId, FeedItemType sourceType, Long sourceId);

    void deleteByClassroomIdAndTargetTypeAndTargetId(Long classroomId, FeedItemType targetType, Long targetId);
}
