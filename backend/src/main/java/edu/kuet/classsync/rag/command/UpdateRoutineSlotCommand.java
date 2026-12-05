package edu.kuet.classsync.rag.command;

import edu.kuet.classsync.routine.dto.RoutineSlotRequest;
import edu.kuet.classsync.routine.service.RoutineService;

public class UpdateRoutineSlotCommand implements AssistantCommand {

    public static final String TYPE = "UPDATE_ROUTINE_SLOT";

    private final RoutineService routineService;
    private final Long slotId;
    private final String subjectCode;
    private final RoutineSlotRequest before;
    private final RoutineSlotRequest after;
    private final String summary;

    public UpdateRoutineSlotCommand(
            RoutineService routineService,
            Long slotId,
            String subjectCode,
            RoutineSlotRequest before,
            RoutineSlotRequest after,
            String summary) {
        this.routineService = routineService;
        this.slotId = slotId;
        this.subjectCode = subjectCode;
        this.before = before;
        this.after = after;
        this.summary = summary;
    }

    @Override public String type() { return TYPE; }
    @Override public String summary() { return summary; }

    @Override
    public Object before() {
        return new RoutineSlotPreview(
                slotId, subjectCode, before.day(), before.startTime(), before.endTime(), before.room());
    }

    @Override
    public Object after() {
        return new RoutineSlotPreview(
                slotId, subjectCode, after.day(), after.startTime(), after.endTime(), after.room());
    }

    @Override
    public Object payload() {
        return new RoutineUpdatePayload(slotId, subjectCode, before, after, summary);
    }

    @Override
    public Object execute() {
        return routineService.updateMatching(slotId, before, after);
    }

    @Override
    public void undo() {
        routineService.updateMatching(slotId, after, before);
    }
}
