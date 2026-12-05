package edu.kuet.classsync.chat.repository;

import edu.kuet.classsync.chat.entity.ChatMessage;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    @Query("""
            SELECT m FROM ChatMessage m
            JOIN FETCH m.sender s
            WHERE m.classroom IS NULL
              AND m.deleted = false
              AND (CAST(:before AS Instant) IS NULL OR m.sentAt < :before)
            ORDER BY m.sentAt DESC, m.id DESC
            """)
    List<ChatMessage> findNewestBefore(@Param("before") Instant before, Pageable pageable);

    @Query("""
            SELECT m FROM ChatMessage m
            JOIN FETCH m.sender s
            WHERE m.classroom.id = :roomId
              AND m.deleted = false
              AND (CAST(:before AS Instant) IS NULL OR m.sentAt < :before)
            ORDER BY m.sentAt DESC, m.id DESC
            """)
    List<ChatMessage> findRoomNewestBefore(
            @Param("roomId") Long roomId,
            @Param("before") Instant before,
            Pageable pageable);

    @Query("""
            SELECT m FROM ChatMessage m
            JOIN FETCH m.sender s
            WHERE m.classroom.id = :roomId
              AND m.deleted = false
              AND m.id > :afterId
            ORDER BY m.id ASC
            """)
    List<ChatMessage> findRoomAfterId(
            @Param("roomId") Long roomId,
            @Param("afterId") Long afterId,
            Pageable pageable);

    @EntityGraph(attributePaths = {"sender", "classroom"})
    Optional<ChatMessage> findByIdAndClassroomId(Long id, Long classroomId);

    @EntityGraph(attributePaths = {"sender", "classroom"})
    Optional<ChatMessage> findByClassroomIdAndSenderIdAndClientMessageId(
            Long classroomId, Long senderId, String clientMessageId);
}
