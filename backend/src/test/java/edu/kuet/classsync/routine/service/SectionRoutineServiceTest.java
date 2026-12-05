package edu.kuet.classsync.routine.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.notification.ClassroomNotificationService;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.routine.dto.CopyScope;
import edu.kuet.classsync.routine.dto.RoutineCopyPreview;
import edu.kuet.classsync.routine.dto.RoutineCopyRequest;
import edu.kuet.classsync.routine.dto.SectionRoutineResponse;
import edu.kuet.classsync.routine.dto.SectionRoutineSlotRequest;
import edu.kuet.classsync.routine.dto.SectionRoutineSlotResponse;
import edu.kuet.classsync.routine.entity.RoutineException;
import edu.kuet.classsync.routine.entity.RoutineExceptionType;
import edu.kuet.classsync.routine.entity.RoutineSlot;
import edu.kuet.classsync.routine.history.RoutineHistory;
import edu.kuet.classsync.routine.repository.RoutineExceptionRepository;
import edu.kuet.classsync.routine.repository.RoutineSlotRepository;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.subject.repository.SubjectRepository;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import edu.kuet.classsync.user.repository.UserRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SectionRoutineServiceTest {

    @Mock ClassroomService classrooms;
    @Mock RoutineSlotRepository slotRepository;
    @Mock RoutineExceptionRepository exceptionRepository;
    @Mock SubjectRepository subjectRepository;
    @Mock UserRepository userRepository;
    @Mock RoutineHistory history;
    @Mock ClassroomNotificationService notificationService;

    CachingRoutineServiceProxy cacheProxy;
    SectionRoutineService service;

    private Classroom room;
    private ClassSection sectionA;
    private ClassSection sectionB;
    private ClassroomMember crMember;
    private Subject subject;
    private User teacher;

    @BeforeEach
    void setUp() {
        cacheProxy = new CachingRoutineServiceProxy(mock(RoutineQueryService.class));
        service = new SectionRoutineService(
                classrooms, slotRepository, exceptionRepository, subjectRepository, userRepository,
                history, cacheProxy, notificationService);

        room = mock(Classroom.class);
        lenient().when(room.getId()).thenReturn(1L);

        sectionA = mock(ClassSection.class);
        lenient().when(sectionA.getId()).thenReturn(10L);
        lenient().when(sectionA.getName()).thenReturn("A");

        sectionB = mock(ClassSection.class);
        lenient().when(sectionB.getId()).thenReturn(20L);
        lenient().when(sectionB.getName()).thenReturn("B");

        crMember = mock(ClassroomMember.class);
        lenient().when(crMember.getRoom()).thenReturn(room);

        subject = new Subject("CSE 3220", "Software Eng", Set.of());
        subject.setId(50L);

        teacher = User.builder()
                .name("Dr. Rahman")
                .email("teacher@kuet.ac.bd")
                .passwordHash("hash")
                .role(new Role(RoleName.TEACHER))
                .build();
        teacher.setId(77L);
    }

    @Test
    void createSlot_overlappingInSameSection_throwsConflict() {
        RoutineSlot existing = new RoutineSlot(
                room, sectionA, DayOfWeek.THURSDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), "301", subject, null);
        existing.setId(100L);

        given(classrooms.requireCrMember(1L)).willReturn(crMember);
        given(history.lock(1L)).willReturn(new RoutineHistory.Context(1L, 1L));
        given(classrooms.requireSection(1L, 10L)).willReturn(sectionA);
        given(slotRepository.findByClassroomIdAndSectionIdAndDay(1L, 10L, DayOfWeek.THURSDAY))
                .willReturn(List.of(existing));

        SectionRoutineSlotRequest req = new SectionRoutineSlotRequest(
                10L, DayOfWeek.THURSDAY, LocalTime.of(9, 30), LocalTime.of(10, 30), "302", 50L, null);

        assertThatThrownBy(() -> service.createSlot(1L, req))
                .isInstanceOf(ConflictException.class);
        verify(slotRepository, never()).save(any());
    }

    @Test
    void createSlot_sameTeacherInOtherSection_flagsTeacherConflict() {
        RoutineSlot otherSectionSlot = new RoutineSlot(
                room, sectionB, DayOfWeek.SUNDAY, LocalTime.of(10, 0), LocalTime.of(11, 0), "305", subject, teacher);
        otherSectionSlot.setId(201L);

        given(classrooms.requireCrMember(1L)).willReturn(crMember);
        given(history.lock(1L)).willReturn(new RoutineHistory.Context(1L, 1L));
        given(classrooms.requireSection(1L, 10L)).willReturn(sectionA);
        given(slotRepository.findByClassroomIdAndSectionIdAndDay(1L, 10L, DayOfWeek.SUNDAY)).willReturn(List.of());
        given(subjectRepository.findById(50L)).willReturn(Optional.of(subject));
        given(userRepository.findById(77L)).willReturn(Optional.of(teacher));
        given(classrooms.isRoomTeacher(1L, teacher)).willReturn(true);
        given(slotRepository.save(any())).willAnswer(inv -> {
            RoutineSlot saved = inv.getArgument(0);
            saved.setId(202L);
            return saved;
        });
        given(slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(1L))
                .willAnswer(inv -> List.of(
                        otherSectionSlot,
                        new RoutineSlot(room, sectionA, DayOfWeek.SUNDAY, LocalTime.of(10, 30), LocalTime.of(11, 30),
                                "301", subject, teacher)));

        SectionRoutineSlotResponse created = service.createSlot(1L, new SectionRoutineSlotRequest(
                10L, DayOfWeek.SUNDAY, LocalTime.of(10, 30), LocalTime.of(11, 30), "301", 50L, 77L));

        assertThat(created.teacherConflicts()).hasSize(1);
        assertThat(created.teacherConflicts().get(0).conflictingSectionName()).isEqualTo("B");
        assertThat(created.teacherConflicts().get(0).teacherId()).isEqualTo(77L);
    }

    @Test
    void datedCancellation_appliesOnlyToTargetWeek_preservesNextWeek() {
        LocalDate cancelledThursday = LocalDate.of(2026, 12, 10);
        LocalDate nextThursday = LocalDate.of(2026, 12, 17);

        RoutineSlot thursdaySlot = new RoutineSlot(
                room, sectionA, DayOfWeek.THURSDAY, LocalTime.of(14, 0), LocalTime.of(15, 0), "Lab 204", subject, teacher);
        thursdaySlot.setId(301L);

        RoutineException cancellation = new RoutineException(
                room, sectionA, thursdaySlot, cancelledThursday, RoutineExceptionType.CANCELLED,
                null, null, null, null, "Seminar");
        cancellation.setId(401L);

        given(classrooms.requireMember(1L)).willReturn(crMember);
        given(classrooms.requireSection(1L, 10L)).willReturn(sectionA);
        given(slotRepository.findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(1L, 10L))
                .willReturn(List.of(thursdaySlot));
        given(slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(1L))
                .willReturn(List.of(thursdaySlot));
        given(exceptionRepository.findByClassroomIdAndSectionIdAndExceptionDateBetween(
                1L, 10L, LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 12)))
                .willReturn(List.of(cancellation));
        given(exceptionRepository.findByClassroomIdAndSectionIdAndExceptionDateBetween(
                1L, 10L, LocalDate.of(2026, 12, 13), LocalDate.of(2026, 12, 19)))
                .willReturn(List.of());

        SectionRoutineResponse week1 = service.getSectionRoutine(1L, 10L, cancelledThursday);
        SectionRoutineResponse week2 = service.getSectionRoutine(1L, 10L, nextThursday);

        assertThat(week1.totalSlots()).isEqualTo(1);
        assertThat(week1.activeSlots()).isZero();
        assertThat(week1.days().get(0).slots().get(0).cancelled()).isTrue();

        assertThat(week2.totalSlots()).isEqualTo(1);
        assertThat(week2.activeSlots()).isEqualTo(1);
        assertThat(week2.days().get(0).slots().get(0).cancelled()).isFalse();
    }

    @Test
    void copyPreview_detectsToAddToReplaceAndTeacherConflicts() {
        RoutineSlot sourceSlot = new RoutineSlot(
                room, sectionA, DayOfWeek.THURSDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), "301", subject, teacher);
        sourceSlot.setId(501L);
        RoutineSlot targetExisting = new RoutineSlot(
                room, sectionB, DayOfWeek.THURSDAY, LocalTime.of(9, 30), LocalTime.of(10, 30), "302", subject, null);
        targetExisting.setId(502L);

        given(classrooms.requireCrMember(1L)).willReturn(crMember);
        given(classrooms.requireSection(1L, 10L)).willReturn(sectionA);
        given(classrooms.requireSection(1L, 20L)).willReturn(sectionB);
        given(slotRepository.findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(1L, 10L))
                .willReturn(List.of(sourceSlot));
        given(slotRepository.findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(1L, 20L))
                .willReturn(List.of(targetExisting));
        given(slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(1L))
                .willReturn(List.of(sourceSlot, targetExisting));

        RoutineCopyPreview preview = service.previewCopy(1L, new RoutineCopyRequest(
                10L, 20L, CopyScope.DAY, DayOfWeek.THURSDAY, null, false));

        assertThat(preview.toAdd()).hasSize(1);
        assertThat(preview.toReplace()).hasSize(1);
        assertThat(preview.toReplace().get(0).id()).isEqualTo(502L);
        assertThat(preview.requiresReplaceConfirmation()).isTrue();
        assertThat(preview.teacherConflicts()).hasSize(1);
        assertThat(preview.teacherConflicts().get(0).conflictingSectionName()).isEqualTo("A");
    }

    @Test
    void copyExecute_withoutReplaceConfirmation_throwsConflict() {
        RoutineSlot sourceSlot = new RoutineSlot(
                room, sectionA, DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(9, 0), "301", subject, null);
        sourceSlot.setId(601L);
        RoutineSlot targetExisting = new RoutineSlot(
                room, sectionB, DayOfWeek.MONDAY, LocalTime.of(8, 30), LocalTime.of(9, 30), "302", subject, null);
        targetExisting.setId(602L);

        given(classrooms.requireCrMember(1L)).willReturn(crMember);
        given(history.lock(1L)).willReturn(new RoutineHistory.Context(1L, 1L));
        given(classrooms.requireSection(1L, 10L)).willReturn(sectionA);
        given(classrooms.requireSection(1L, 20L)).willReturn(sectionB);
        given(slotRepository.findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(1L, 10L))
                .willReturn(List.of(sourceSlot));
        given(slotRepository.findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(1L, 20L))
                .willReturn(List.of(targetExisting));
        given(slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(1L))
                .willReturn(List.of(sourceSlot, targetExisting));

        RoutineCopyRequest unconfirmed = new RoutineCopyRequest(
                10L, 20L, CopyScope.WEEK, null, null, false);

        assertThatThrownBy(() -> service.executeCopy(1L, unconfirmed))
                .isInstanceOf(ConflictException.class);
        verify(slotRepository, never()).delete(any());
        verify(slotRepository, never()).save(any());
    }

    @Test
    void sectionCache_isolatesBySectionAndWeek_andInvalidatesOnMutation() {
        RoutineSlot slotA = new RoutineSlot(
                room, sectionA, DayOfWeek.SUNDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), "301", subject, null);
        slotA.setId(701L);

        given(classrooms.requireMember(1L)).willReturn(crMember);
        given(classrooms.requireSection(1L, 10L)).willReturn(sectionA);
        given(slotRepository.findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(1L, 10L))
                .willReturn(List.of(slotA));
        given(slotRepository.findByClassroomIdOrderByDayAscStartTimeAsc(1L))
                .willReturn(List.of(slotA));

        LocalDate week1 = LocalDate.of(2026, 12, 6);
        LocalDate week2 = LocalDate.of(2026, 12, 13);

        SectionRoutineResponse r1 = service.getSectionRoutine(1L, 10L, week1);
        SectionRoutineResponse r1Cached = service.getSectionRoutine(1L, 10L, week1);
        SectionRoutineResponse r2 = service.getSectionRoutine(1L, 10L, week2);

        assertThat(r1Cached).isSameAs(r1);
        assertThat(r2).isNotSameAs(r1);
        verify(slotRepository, times(2)).findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(1L, 10L);

        cacheProxy.invalidateSection(1L, 10L);
        service.getSectionRoutine(1L, 10L, week1);
        verify(slotRepository, times(3)).findByClassroomIdAndSectionIdOrderByDayAscStartTimeAsc(1L, 10L);
    }
}
