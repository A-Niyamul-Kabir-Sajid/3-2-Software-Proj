package edu.kuet.classsync.notice.repository;

import edu.kuet.classsync.notice.entity.Notice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NoticeRepository extends JpaRepository<Notice, Long> {

    @EntityGraph(attributePaths = "author")
    @Query("select n from Notice n where n.classroom is null")
    Page<Notice> findAllBy(Pageable pageable);

    @EntityGraph(attributePaths = "author")
    @Query("""
            SELECT n FROM Notice n
            WHERE n.classroom is null AND (LOWER(n.title) LIKE :pattern
               OR LOWER(COALESCE(n.body, '')) LIKE :pattern)
            """)
    Page<Notice> search(@Param("pattern") String pattern, Pageable pageable);

    java.util.List<Notice> findByClassroomIsNull();

    @EntityGraph(attributePaths = "author")
    @Query("select n from Notice n where n.classroom.id = :room and n.archived = false and (lower(n.title) like :pattern or lower(coalesce(n.body, '')) like :pattern) order by n.pinned desc, n.id desc")
    Page<Notice> inRoom(@Param("room") Long room, @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"author", "sections", "subjects"})
    java.util.List<Notice> findByClassroomIdOrderByPinnedDescIdDesc(Long roomId);

    @EntityGraph(attributePaths = {"author", "sections", "subjects"})
    java.util.Optional<Notice> findByIdAndClassroomId(Long id, Long roomId);
}
