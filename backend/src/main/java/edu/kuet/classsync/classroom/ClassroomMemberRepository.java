package edu.kuet.classsync.classroom;

import edu.kuet.classsync.user.entity.RoleName;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassroomMemberRepository extends JpaRepository<ClassroomMember, Long> {
    Optional<ClassroomMember> findByRoomLegacyMarkerAndUserEmailAndApprovedTrue(String marker, String email);
    Optional<ClassroomMember> findByRoomIdAndUserEmailAndApprovedTrue(Long roomId, String email);
    List<ClassroomMember> findByUserIdOrderById(Long userId);
    Optional<ClassroomMember> findByRoomIdAndUserId(Long roomId, Long userId);
    List<ClassroomMember> findByRoomIdAndApprovedFalseOrderById(Long roomId);
    List<ClassroomMember> findByRoomIdAndApprovedTrueOrderById(Long roomId);
    List<ClassroomMember> findByRoomIdAndRoleAndApprovedTrueOrderById(Long roomId, RoleName role);
}
