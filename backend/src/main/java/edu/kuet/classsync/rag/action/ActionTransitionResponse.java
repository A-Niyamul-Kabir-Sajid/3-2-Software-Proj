package edu.kuet.classsync.rag.action;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ActionTransitionResponse(String status, Object result) {

    public static ActionTransitionResponse of(ActionStatus status) {
        return new ActionTransitionResponse(status.name(), null);
    }

    public static ActionTransitionResponse applied(Object result) {
        return new ActionTransitionResponse(ActionStatus.APPLIED.name(), result);
    }
}
