package edu.kuet.classsync.classroom;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

interface ClassroomMemberRepository extends JpaRepository<ClassroomMember, Long> {
    Optional<ClassroomMember> findByRoomLegacyMarkerAndUserEmailAndApprovedTrue(String marker, String email);
    List<ClassroomMember> findByUserIdOrderById(Long userId);
    Optional<ClassroomMember> findByRoomIdAndUserId(Long roomId, Long userId);
    List<ClassroomMember> findByRoomIdAndApprovedFalseOrderById(Long roomId);
}
