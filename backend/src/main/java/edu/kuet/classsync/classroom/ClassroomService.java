package edu.kuet.classsync.classroom;

import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.common.exception.*;
import edu.kuet.classsync.upload.drive.ClassroomDriveConnection;
import edu.kuet.classsync.upload.drive.ClassroomDriveConnectionRepository;
import edu.kuet.classsync.upload.drive.DriveConnectionStatus;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Transactional
public class ClassroomService {
    public record Room(Long id, String name, RoleName role, boolean approved, String studentKey, boolean teacherCreator, boolean legacy) {}
    public record Applicant(Long id, String name, String email) {}
    public record Section(Long id, String name) {}
    public record Workspace(Room room, List<Section> sections, Long selectedSection) {}
    public record Invitation(String token, java.time.Instant expiresAt) {}
    public record LeaveResult(
            Long roomId,
            String roomName,
            RoleName previousRole,
            boolean withdrawnRequest,
            boolean driveHandoverRequired,
            String successorEmail,
            String message) {}
    private final ClassSectionRepository sections;
    private final ClassroomRepository rooms;
    private final ClassroomMemberRepository members;
    private final CurrentUserProvider current;
    private final UserRepository users;
    private final ClassroomDriveConnectionRepository driveConnections;
    private final ApplicationEventPublisher events;

    ClassroomService(
            ClassroomRepository rooms,
            ClassroomMemberRepository members,
            CurrentUserProvider current,
            UserRepository users,
            ClassSectionRepository sections,
            ClassroomDriveConnectionRepository driveConnections,
            ApplicationEventPublisher events) {
        this.sections = sections;
        this.rooms = rooms;
        this.members = members;
        this.current = current;
        this.users = users;
        this.driveConnections = driveConnections;
        this.events = events;
    }

    private Room view(ClassroomMember m) {
        boolean teacherCreator = m.role == RoleName.TEACHER && m.room.creator.getId().equals(m.user.getId());
        return new Room(m.room.getId(), m.room.name, m.role, m.approved,
                m.approved && (m.role == RoleName.CR || teacherCreator) ? m.room.studentKey : null, teacherCreator,
                "original".equals(m.room.legacyMarker));
    }

    public List<Room> mine() {
        return members.findByUserIdOrderById(current.get().getId()).stream().map(this::view).toList();
    }

    public Room create(String name, RoleName role) {
        if (role != RoleName.CR && role != RoleName.TEACHER) throw new BadRequestException("Choose CR or TEACHER");
        User user = current.get();
        Classroom room = rooms.save(new Classroom(name.strip(), user));
        sections.save(new ClassSection(room, "General"));
        return view(members.save(new ClassroomMember(room, user, role, true)));
    }

    public Room request(String key) {
        User user = current.get();
        Classroom room = rooms.findByStudentKey(key.strip()).orElseThrow(() -> new BadRequestException("Invalid classroom key"));
        return view(members.findByRoomIdAndUserId(room.getId(), user.getId())
                .orElseGet(() -> members.save(new ClassroomMember(room, user, RoleName.STUDENT, false))));
    }

    public Workspace workspace(Long roomId) {
        ClassroomMember actor = manager(roomId);
        return new Workspace(view(actor), sections.findByRoomIdOrderById(roomId).stream()
                .map(s -> new Section(s.getId(), s.name)).toList(), actor.section == null ? null : actor.section.getId());
    }

    public void addSection(Long roomId, String name) {
        ClassroomMember actor = manager(roomId);
        if (actor.role != RoleName.CR && !view(actor).teacherCreator()) throw new ForbiddenOperationException("Classroom manager required");
        Classroom room = rooms.findLockedById(roomId).orElseThrow();
        if (sections.existsByRoomIdAndNameIgnoreCase(roomId, name.strip())) throw new BadRequestException("Section already exists");
        sections.save(new ClassSection(room, name.strip()));
    }

    public void selectSection(Long roomId, Long sectionId) {
        ClassroomMember actor = manager(roomId);
        actor.section = sections.findByIdAndRoomId(sectionId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Section", sectionId));
    }

    public Invitation invite(Long roomId) {
        requireCr(roomId);
        Classroom room = rooms.findLockedById(roomId).orElseThrow();
        room.teacherKey = java.util.UUID.randomUUID().toString();
        room.teacherKeyExpires = java.time.Instant.now().plus(java.time.Duration.ofDays(1));
        return new Invitation(room.teacherKey, room.teacherKeyExpires);
    }

    public void revoke(Long roomId) {
        requireCr(roomId);
        Classroom room = rooms.findLockedById(roomId).orElseThrow();
        room.teacherKey = null;
        room.teacherKeyExpires = null;
    }

    public Room redeem(String token) {
        User user = current.get();
        Classroom room = rooms.findByTeacherKey(token.strip()).filter(r -> r.teacherKeyExpires.isAfter(java.time.Instant.now()))
                .orElseThrow(() -> new BadRequestException("Teacher invitation expired or invalid"));
        ClassroomMember member = members.findByRoomIdAndUserId(room.getId(), user.getId())
                .orElseGet(() -> new ClassroomMember(room, user, RoleName.TEACHER, true));
        if (member.role == RoleName.CR) throw new BadRequestException("Already a classroom CR");
        member.role = RoleName.TEACHER;
        member.approved = true;
        room.teacherKey = null;
        room.teacherKeyExpires = null;
        return view(members.save(member));
    }

    public void rotate(Long roomId) {
        requireCr(roomId);
        rooms.findLockedById(roomId).orElseThrow().studentKey = java.util.UUID.randomUUID().toString();
    }

    public ClassroomMember requireMember(Long roomId) {
        return manager(roomId);
    }

    public java.util.Optional<ClassroomMember> findApprovedMember(Long roomId, Long userId) {
        return members.findByRoomIdAndUserId(roomId, userId).filter(m -> m.approved);
    }

    public ClassroomMember requireCrMember(Long roomId) {
        ClassroomMember actor = manager(roomId);
        if (actor.role != RoleName.CR) throw new ForbiddenOperationException("Classroom CR required");
        return actor;
    }

    public ClassSection requireSection(Long roomId, Long sectionId) {
        return sections.findByIdAndRoomId(sectionId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("ClassSection", sectionId));
    }

    public List<ClassSection> listSections(Long roomId) {
        return sections.findByRoomIdOrderById(roomId);
    }

    public List<User> listTeachers(Long roomId) {
        java.util.LinkedHashMap<Long, User> byId = new java.util.LinkedHashMap<>();
        for (ClassroomMember m : members.findByRoomIdAndApprovedTrueOrderById(roomId)) {
            if (m.role == RoleName.TEACHER || m.user.hasRole(RoleName.TEACHER)) {
                byId.put(m.user.getId(), m.user);
            }
        }
        return List.copyOf(byId.values());
    }

    public boolean isRoomTeacher(Long roomId, User user) {
        if (user.hasRole(RoleName.TEACHER)) {
            return true;
        }
        return members.findByRoomIdAndUserId(roomId, user.getId())
                .filter(m -> m.approved && m.role == RoleName.TEACHER)
                .isPresent();
    }

    ClassroomMember manager(Long roomId) {
        return members.findByRoomIdAndUserId(roomId, current.get().getId())
                .filter(m -> m.approved).orElseThrow(() -> new ForbiddenOperationException("Classroom membership required"));
    }

    private void requireCr(Long roomId) {
        if (manager(roomId).role != RoleName.CR) throw new ForbiddenOperationException("Classroom CR required");
    }

    public List<Applicant> pending(Long roomId) {
        requireCr(roomId);
        return members.findByRoomIdAndApprovedFalseOrderById(roomId).stream()
                .map(m -> new Applicant(m.user.getId(), m.user.getName(), m.user.getEmail())).toList();
    }

    public void approve(Long roomId, Long userId) {
        requireCr(roomId);
        ClassroomMember target = members.findByRoomIdAndUserId(roomId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Join request", userId));
        target.approved = true;
    }

    public void appoint(Long roomId, String email) {
        ClassroomMember actor = manager(roomId);
        boolean teacherCreator = view(actor).teacherCreator();
        if (!teacherCreator && actor.role != RoleName.CR) throw new ForbiddenOperationException("Classroom manager required");
        promoteSuccessor(actor.room, actor, teacherCreator, email);
    }

    /**
     * Removes the current user from a classroom (or withdraws a pending join request) while
     * safeguarding sole-CR continuity and revoking Google Drive credentials if the departing CR
     * owns the classroom Drive connection.
     */
    public LeaveResult leave(Long roomId, String successorEmail) {
        Classroom room = rooms.findLockedById(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Classroom", roomId));
        User actor = current.get();
        ClassroomMember member = members.findByRoomIdAndUserId(roomId, actor.getId())
                .orElseThrow(() -> new ForbiddenOperationException("Classroom membership required"));

        if (!member.approved) {
            members.delete(member);
            return new LeaveResult(
                    room.getId(), room.name, member.role, true, false, null,
                    "Withdrew join request for " + room.name + ".");
        }

        List<ClassroomMember> approvedMembers = members.findByRoomIdAndApprovedTrueOrderById(roomId);
        long otherApproved = approvedMembers.stream()
                .filter(m -> !m.user.getId().equals(actor.getId()))
                .count();
        long otherCrs = approvedMembers.stream()
                .filter(m -> m.role == RoleName.CR && !m.user.getId().equals(actor.getId()))
                .count();

        boolean isTeacherCreator = view(member).teacherCreator();
        boolean needsSuccessor = (member.role == RoleName.CR || isTeacherCreator)
                && otherCrs == 0
                && otherApproved > 0;
        String normalizedSuccessor = null;

        if (needsSuccessor) {
            if (successorEmail == null || successorEmail.isBlank()) {
                throw new ConflictException(member.role == RoleName.CR
                        ? "You are the only CR. Appoint another CR (or provide a successor email) before leaving this classroom."
                        : "Appoint a CR before leaving while other members remain in this classroom.");
            }
            normalizedSuccessor = promoteSuccessor(room, member, isTeacherCreator, successorEmail);
        } else if (successorEmail != null && !successorEmail.isBlank()
                && (member.role == RoleName.CR || isTeacherCreator)) {
            normalizedSuccessor = promoteSuccessor(room, member, isTeacherCreator, successorEmail);
        }

        boolean driveHandoverRequired = false;
        ClassroomDriveConnection conn = driveConnections.findByClassroomId(roomId).orElse(null);
        if (conn != null
                && conn.getOwnerUser().getId().equals(actor.getId())
                && (conn.getStatus() == DriveConnectionStatus.CONNECTED
                        || conn.getStatus() == DriveConnectionStatus.EXPIRED)) {
            conn.setStatus(DriveConnectionStatus.HANDOVER_REQUIRED);
            conn.setEncryptedRefreshToken(null);
            conn.setLastError("Previous CR left the classroom. Another CR must complete Google Drive handover.");
            driveHandoverRequired = true;
        }

        members.delete(member);
        events.publishEvent(new ClassroomMemberLeftEvent(roomId, actor.getId()));

        StringBuilder msg = new StringBuilder("Left ").append(room.name).append('.');
        if (normalizedSuccessor != null) {
            msg.append(" Promoted ").append(normalizedSuccessor).append(" to CR.");
        }
        if (driveHandoverRequired) {
            msg.append(" Google Drive storage now requires CR handover.");
        }
        return new LeaveResult(
                room.getId(), room.name, member.role, false, driveHandoverRequired,
                normalizedSuccessor, msg.toString());
    }

    private String promoteSuccessor(
            Classroom room, ClassroomMember actorMember, boolean isTeacherCreator, String email) {
        String normalized = User.normalizeEmail(email);
        User successor = users.findByEmail(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Account", email));
        if (successor.getId().equals(actorMember.user.getId())) {
            throw new BadRequestException("Choose another member as successor CR");
        }
        ClassroomMember target = members.findByRoomIdAndUserId(room.getId(), successor.getId()).orElse(null);
        if (target == null && isTeacherCreator) {
            members.save(new ClassroomMember(room, successor, RoleName.CR, true));
            return normalized;
        }
        if (target == null || !target.approved) {
            throw new BadRequestException("Choose an approved classroom member");
        }
        if (target.role == RoleName.TEACHER) {
            throw new BadRequestException("Choose a student to promote");
        }
        target.role = RoleName.CR;
        return normalized;
    }
}
