package edu.kuet.classsync.routine.entity;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.common.entity.BaseEntity;
import edu.kuet.classsync.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalTime;

/** Single-date cancellation or time/room/teacher override for a recurring {@link RoutineSlot}. */
@Entity
@Table(name = "routine_exceptions", uniqueConstraints = @UniqueConstraint(
        name = "uk_routine_exceptions_slot_date",
        columnNames = {"slot_id", "exception_date"}))
public class RoutineException extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "section_id", nullable = false)
    private ClassSection section;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "slot_id", nullable = false)
    private RoutineSlot slot;

    @Column(name = "exception_date", nullable = false)
    private LocalDate exceptionDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoutineExceptionType type;

    @Column(name = "override_start_time")
    private LocalTime overrideStartTime;

    @Column(name = "override_end_time")
    private LocalTime overrideEndTime;

    @Column(name = "override_room", length = 30)
    private String overrideRoom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "override_teacher_id")
    private User overrideTeacher;

    @Column(length = 250)
    private String note;

    protected RoutineException() { }

    public RoutineException(Classroom classroom, ClassSection section, RoutineSlot slot, LocalDate exceptionDate,
                            RoutineExceptionType type, LocalTime overrideStartTime, LocalTime overrideEndTime,
                            String overrideRoom, User overrideTeacher, String note) {
        this.classroom = classroom;
        this.section = section;
        this.slot = slot;
        this.exceptionDate = exceptionDate;
        this.type = type;
        this.overrideStartTime = overrideStartTime;
        this.overrideEndTime = overrideEndTime;
        this.overrideRoom = overrideRoom;
        this.overrideTeacher = overrideTeacher;
        this.note = note;
    }

    public Classroom getClassroom() { return classroom; }

    public ClassSection getSection() { return section; }

    public RoutineSlot getSlot() { return slot; }

    public LocalDate getExceptionDate() { return exceptionDate; }

    public RoutineExceptionType getType() { return type; }

    public void setType(RoutineExceptionType type) { this.type = type; }

    public LocalTime getOverrideStartTime() { return overrideStartTime; }

    public void setOverrideStartTime(LocalTime overrideStartTime) { this.overrideStartTime = overrideStartTime; }

    public LocalTime getOverrideEndTime() { return overrideEndTime; }

    public void setOverrideEndTime(LocalTime overrideEndTime) { this.overrideEndTime = overrideEndTime; }

    public String getOverrideRoom() { return overrideRoom; }

    public void setOverrideRoom(String overrideRoom) { this.overrideRoom = overrideRoom; }

    public User getOverrideTeacher() { return overrideTeacher; }

    public void setOverrideTeacher(User overrideTeacher) { this.overrideTeacher = overrideTeacher; }

    public String getNote() { return note; }

    public void setNote(String note) { this.note = note; }
}
