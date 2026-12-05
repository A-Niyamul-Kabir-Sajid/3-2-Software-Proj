package edu.kuet.classsync.classroom;

import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the KUET CSE 3rd Year 2nd Term demo classroom (SEC - A & SEC - B), demo CR/teachers,
 * and all 44 weekly timetable slots when {@code DemoDataSeeder} runs.
 */
@Component
public class ClassroomDemoSeeder {

    public static final String DEMO_ROOM_NAME = "KUET CSE 3-2";

    private final ClassroomRepository rooms;
    private final ClassSectionRepository sections;
    private final ClassroomMemberRepository members;
    private final RoutineSlotRepository slots;

    ClassroomDemoSeeder(
            ClassroomRepository rooms,
            ClassSectionRepository sections,
            ClassroomMemberRepository members,
            RoutineSlotRepository slots) {
        this.rooms = rooms;
        this.sections = sections;
        this.members = members;
        this.slots = slots;
    }

    @Transactional
    public void seedKuetCse32Classroom(
            User cr,
            User waliulSir,
            User nabilSir,
            User shaownSir,
            User student1,
            User student2,
            Map<String, Subject> subjects) {
        Classroom room = members.findByUserIdOrderById(cr.getId()).stream()
                .map(ClassroomMember::getRoom)
                .filter(r -> DEMO_ROOM_NAME.equals(r.getName()) && r.getLegacyMarker() == null)
                .findFirst()
                .orElseGet(() -> rooms.save(new Classroom(DEMO_ROOM_NAME, cr)));

        ClassSection secA = ensureSection(room, "SEC - A");
        ClassSection secB = ensureSection(room, "SEC - B");

        ClassroomMember crMember = ensureMember(room, cr, RoleName.CR, true);
        if (crMember.getSection() == null) {
            crMember.setSection(secA);
        }
        ensureMember(room, waliulSir, RoleName.TEACHER, true);
        ensureMember(room, nabilSir, RoleName.TEACHER, true);
        ensureMember(room, shaownSir, RoleName.TEACHER, true);

        ClassroomMember s1Member = ensureMember(room, student1, RoleName.STUDENT, true);
        if (s1Member.getSection() == null) {
            s1Member.setSection(secA);
        }
        ensureMember(room, student2, RoleName.STUDENT, false);

        if (!slots.findByClassroomIdOrderByDayAscStartTimeAsc(room.getId()).isEmpty()) {
            return;
        }

        List<RoutineSlot> seeded = new ArrayList<>(44);
        // SEC - A (KUET CSE 3rd Year 2nd Term)
        add(seeded, room, secA, DayOfWeek.SUNDAY, 8, 0, 10, 30, "CSE-305", subjects.get("CSE 3210"), waliulSir);
        add(seeded, room, secA, DayOfWeek.SUNDAY, 10, 40, 11, 30, "B-306", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secA, DayOfWeek.SUNDAY, 11, 30, 12, 20, "B-306", subjects.get("CSE 3211"), null);
        add(seeded, room, secA, DayOfWeek.SUNDAY, 12, 20, 13, 10, "B-306", subjects.get("CSE 3217"), null);

        add(seeded, room, secA, DayOfWeek.MONDAY, 8, 0, 10, 30, "CSE-103", subjects.get("CSE 3218"), null);
        add(seeded, room, secA, DayOfWeek.MONDAY, 10, 40, 11, 30, "B-102", subjects.get("CSE 3217"), null);
        add(seeded, room, secA, DayOfWeek.MONDAY, 11, 30, 12, 20, "B-102", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secA, DayOfWeek.MONDAY, 12, 20, 13, 10, "B-102", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secA, DayOfWeek.MONDAY, 14, 30, 17, 0, "CSE-103", subjects.get("CSE 3220"), shaownSir);

        add(seeded, room, secA, DayOfWeek.TUESDAY, 8, 0, 10, 30, "CSE-305", subjects.get("CSE 3210"), waliulSir);
        add(seeded, room, secA, DayOfWeek.TUESDAY, 10, 40, 11, 30, "B-306", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secA, DayOfWeek.TUESDAY, 11, 30, 12, 20, "B-306", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secA, DayOfWeek.TUESDAY, 12, 20, 13, 10, "B-306", subjects.get("HUM 3247"), null);

        add(seeded, room, secA, DayOfWeek.WEDNESDAY, 8, 0, 10, 30, "CSE-103", subjects.get("CSE 3212"), null);
        add(seeded, room, secA, DayOfWeek.WEDNESDAY, 10, 40, 13, 10, "B-306", subjects.get("CSE 3200"), null);
        add(seeded, room, secA, DayOfWeek.WEDNESDAY, 14, 30, 15, 20, "B-306", subjects.get("HUM 3247"), null);
        add(seeded, room, secA, DayOfWeek.WEDNESDAY, 15, 20, 16, 10, "B-306", subjects.get("CSE 3211"), null);

        add(seeded, room, secA, DayOfWeek.THURSDAY, 9, 40, 10, 30, "B-102", subjects.get("HUM 3247"), null);
        add(seeded, room, secA, DayOfWeek.THURSDAY, 10, 40, 11, 30, "B-102", subjects.get("CSE 3217"), null);
        add(seeded, room, secA, DayOfWeek.THURSDAY, 11, 30, 12, 20, "B-102", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secA, DayOfWeek.THURSDAY, 12, 20, 13, 10, "B-102", subjects.get("CSE 3211"), null);
        add(seeded, room, secA, DayOfWeek.THURSDAY, 14, 30, 17, 0, "CSE-306/501", subjects.get("CSE 3230"), null);

        // SEC - B (KUET CSE 3rd Year 2nd Term)
        add(seeded, room, secB, DayOfWeek.SUNDAY, 8, 0, 10, 30, "CSE-103", subjects.get("CSE 3218"), null);
        add(seeded, room, secB, DayOfWeek.SUNDAY, 10, 40, 11, 30, "B-502", subjects.get("CSE 3217"), null);
        add(seeded, room, secB, DayOfWeek.SUNDAY, 11, 30, 12, 20, "B-502", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secB, DayOfWeek.SUNDAY, 12, 20, 13, 10, "B-502", subjects.get("CSE 3211"), null);
        add(seeded, room, secB, DayOfWeek.SUNDAY, 14, 30, 17, 0, "CSE-103", subjects.get("CSE 3220"), shaownSir);

        add(seeded, room, secB, DayOfWeek.MONDAY, 9, 40, 10, 30, "B-306", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secB, DayOfWeek.MONDAY, 10, 40, 11, 30, "B-306", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secB, DayOfWeek.MONDAY, 11, 30, 12, 20, "B-306", subjects.get("CSE 3217"), null);
        add(seeded, room, secB, DayOfWeek.MONDAY, 14, 30, 17, 0, "CSE-305", subjects.get("CSE 3210"), waliulSir);

        add(seeded, room, secB, DayOfWeek.TUESDAY, 8, 0, 8, 50, "B-306", subjects.get("CSE 3209"), waliulSir);
        add(seeded, room, secB, DayOfWeek.TUESDAY, 8, 50, 9, 40, "B-306", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secB, DayOfWeek.TUESDAY, 9, 40, 10, 30, "B-306", subjects.get("HUM 3247"), null);
        add(seeded, room, secB, DayOfWeek.TUESDAY, 10, 40, 13, 10, "B-306", subjects.get("CSE 3200"), null);
        add(seeded, room, secB, DayOfWeek.TUESDAY, 14, 30, 17, 0, "CSE-103", subjects.get("CSE 3212"), null);

        add(seeded, room, secB, DayOfWeek.WEDNESDAY, 10, 40, 13, 10, "CSE-305", subjects.get("CSE 3210"), waliulSir);
        add(seeded, room, secB, DayOfWeek.WEDNESDAY, 14, 30, 15, 20, "B-502", subjects.get("CSE 3211"), null);
        add(seeded, room, secB, DayOfWeek.WEDNESDAY, 15, 20, 16, 10, "B-502", subjects.get("HUM 3247"), null);

        add(seeded, room, secB, DayOfWeek.THURSDAY, 8, 50, 9, 40, "B-306", subjects.get("CSE 3217"), null);
        add(seeded, room, secB, DayOfWeek.THURSDAY, 9, 40, 10, 30, "B-306", subjects.get("CSE 3211"), null);
        add(seeded, room, secB, DayOfWeek.THURSDAY, 10, 40, 11, 30, "B-306", subjects.get("CSE 3219"), nabilSir);
        add(seeded, room, secB, DayOfWeek.THURSDAY, 11, 30, 12, 20, "B-306", subjects.get("HUM 3247"), null);
        add(seeded, room, secB, DayOfWeek.THURSDAY, 14, 30, 17, 0, "CSE-306/501", subjects.get("CSE 3230"), null);

        slots.saveAll(seeded);
    }

    private ClassSection ensureSection(Classroom room, String name) {
        return sections.findByRoomIdOrderById(room.getId()).stream()
                .filter(s -> name.equalsIgnoreCase(s.getName()))
                .findFirst()
                .orElseGet(() -> sections.save(new ClassSection(room, name)));
    }

    private ClassroomMember ensureMember(Classroom room, User user, RoleName role, boolean approved) {
        return members.findByRoomIdAndUserId(room.getId(), user.getId())
                .orElseGet(() -> members.save(new ClassroomMember(room, user, role, approved)));
    }

    private static void add(
            List<RoutineSlot> list,
            Classroom room,
            ClassSection section,
            DayOfWeek day,
            int sh,
            int sm,
            int eh,
            int em,
            String roomNo,
            Subject subject,
            User teacher) {
        list.add(new RoutineSlot(room, section, day, LocalTime.of(sh, sm), LocalTime.of(eh, em), roomNo, subject, teacher));
    }
}

