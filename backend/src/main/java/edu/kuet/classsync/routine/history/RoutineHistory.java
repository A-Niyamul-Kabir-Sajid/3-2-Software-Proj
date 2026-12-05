package edu.kuet.classsync.routine.history;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.auth.CurrentUserProvider;
import edu.kuet.classsync.common.exception.*;
import edu.kuet.classsync.routine.dto.RoutineSlotRequest;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class RoutineHistory {
    public record Preview(Long id, java.util.UUID operationId, Long slotId, RoutineSlotRequest before, RoutineSlotRequest after,
                          RoutineChange.State state, long revision) {}
    public record Context(Long room, Long actor) {}
    private final CurrentUserProvider current;
    private final JdbcTemplate jdbc;
    private final RoutineChanges changes;
    private final ObjectMapper json;
    public RoutineHistory(CurrentUserProvider current, JdbcTemplate jdbc, RoutineChanges changes, ObjectMapper json) {
        this.current=current;
        this.jdbc=jdbc;
        this.changes=changes;
        this.json=json;
    }

    // Serialize timetable mutations, including overlap checks before creation.
    public Context lock() {
        Long room = jdbc.queryForObject("select id from classroom where legacy_marker='original' for update", Long.class);
        return new Context(room, current.get().getId());
    }

    public Context lock(Long roomId) {
        Long room = jdbc.queryForObject("select id from classroom where id=? for update", Long.class, roomId);
        return new Context(room, current.get().getId());
    }
    private String encode(RoutineSlotRequest value) {
        try { return value == null ? null : json.writeValueAsString(value); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }
    public RoutineSlotRequest decode(String value) {
        try { return value == null ? null : json.readValue(value, RoutineSlotRequest.class); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }
    public void record(Context ctx, Long slot, RoutineSlotRequest before, RoutineSlotRequest after) {
        record(ctx, null, slot, before, after, null);
    }

    public void record(Context ctx, Long sectionId, Long slot, RoutineSlotRequest before, RoutineSlotRequest after, String summary) {
        for (RoutineChange entry : changes.findBySlotIdAndStateOrderByIdAsc(slot, RoutineChange.State.UNDONE))
            entry.state = RoutineChange.State.SUPERSEDED;
        RoutineChange entry = new RoutineChange();
        entry.operationId = transactionId();
        entry.roomId=ctx.room(); entry.actorId=ctx.actor(); entry.sectionId=sectionId; entry.slotId=slot;
        entry.summary=summary;
        entry.beforeJson=encode(before); entry.afterJson=encode(after);
        changes.save(entry);
    }
    private record Operation(java.util.UUID id) implements org.springframework.transaction.support.TransactionSynchronization {}

    private java.util.UUID transactionId() {
        var synchronizations = org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations();
        for (var synchronization : synchronizations)
            if (synchronization instanceof Operation operation) return operation.id();
        Operation operation = new Operation(java.util.UUID.randomUUID());
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(operation);
        return operation.id();
    }

    public List<RoutineChange> operation(RoutineChange entry, boolean redo) {
        var members = new java.util.ArrayList<>(changes.findByOperationIdOrderByIdAsc(entry.operationId));
        if (!redo) java.util.Collections.reverse(members);
        return members;
    }

    private Preview preview(RoutineChange entry) {
        return new Preview(entry.getId(),entry.operationId,entry.slotId,decode(entry.beforeJson),decode(entry.afterJson),entry.state,entry.revision);
    }
    public List<Preview> list(Context ctx) {
        return changes.findByRoomIdAndActorIdOrderByIdDesc(ctx.room(),ctx.actor()).stream().map(this::preview).toList();
    }
    public List<RoutineChange> listEntities(Context ctx) {
        return changes.findByRoomIdAndActorIdOrderByIdDesc(ctx.room(), ctx.actor());
    }
    public RoutineChange latest(Context ctx) {
        return changes.findFirstByRoomIdAndActorIdAndStateOrderByIdDesc(ctx.room(),ctx.actor(),RoutineChange.State.APPLIED)
            .orElseThrow(() -> new ConflictException("Nothing to undo"));
    }
    public RoutineChange owned(Context ctx, Long id) {
        return changes.findById(id).filter(e -> e.roomId.equals(ctx.room()) && e.actorId.equals(ctx.actor()))
            .orElseThrow(() -> new ResourceNotFoundException("Routine change",id));
    }
    public void checkOrder(RoutineChange entry, boolean redo) {
        if (entry.state == RoutineChange.State.SUPERSEDED ||
            changes.existsBySlotIdAndStateAndIdGreaterThan(entry.slotId,RoutineChange.State.APPLIED,entry.getId()))
            throw new ConflictException("A newer change affects this slot");
        if (redo && !changes.findBySlotIdAndStateOrderByIdAsc(entry.slotId,RoutineChange.State.UNDONE).get(0).getId().equals(entry.getId()))
            throw new ConflictException("Redo the earlier change to this slot first");
    }
    public void restore(Long id, RoutineSlotRequest s) {
        jdbc.update("insert into routine_slots(id,day_of_week,start_time,end_time,room,subject_id,teacher_id,created_at,updated_at) values(?,?,?,?,?,?,?,current_timestamp,current_timestamp)",
            id,s.day().name(),s.startTime(),s.endTime(),s.room(),s.subjectId(),s.teacherId());
    }
    public void restore(Long id, Long roomId, Long sectionId, RoutineSlotRequest s) {
        jdbc.update("insert into routine_slots(id,classroom_id,section_id,day_of_week,start_time,end_time,room,subject_id,teacher_id,created_at,updated_at) values(?,?,?,?,?,?,?,?,?,current_timestamp,current_timestamp)",
            id,roomId,sectionId,s.day().name(),s.startTime(),s.endTime(),s.room(),s.subjectId(),s.teacherId());
    }
}
