package edu.kuet.classsync.rag.action.state;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.rag.action.ActionStatus;
import org.junit.jupiter.api.Test;

class ActionStateTest {

    @Test
    void pending_canBeConfirmedOrCancelled() {
        AssistantActionState state = AssistantActionStateFactory.from(ActionStatus.PENDING);

        assertThat(state.confirm()).isEqualTo(ActionStatus.APPLIED);
        assertThat(state.cancel()).isEqualTo(ActionStatus.CANCELLED);
    }

    @Test
    void cancelled_confirm_throwsConflict() {
        assertThatThrownBy(() -> AssistantActionStateFactory.from(ActionStatus.CANCELLED).confirm())
                .isInstanceOf(ConflictException.class);
    }
}
