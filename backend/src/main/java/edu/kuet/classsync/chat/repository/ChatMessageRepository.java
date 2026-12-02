package edu.kuet.classsync.chat.repository;

import edu.kuet.classsync.chat.entity.ChatMessage;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    @Query("""
            SELECT m FROM ChatMessage m
            JOIN FETCH m.sender s
            WHERE m.deleted = false
              AND (:before IS NULL OR m.sentAt < :before)
            ORDER BY m.sentAt DESC
            """)
    List<ChatMessage> findNewestBefore(
            @Param("before") Instant before,
            org.springframework.data.domain.Pageable pageable);
}
