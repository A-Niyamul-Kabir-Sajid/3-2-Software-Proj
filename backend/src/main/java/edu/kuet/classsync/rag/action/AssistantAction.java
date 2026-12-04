package edu.kuet.classsync.rag.action;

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

@Entity
@Table(name = "assistant_actions")
public class AssistantAction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false)
    private User createdBy;

    @Column(nullable = false, length = 2000)
    private String prompt;

    @Column(name = "command_type", nullable = false, length = 80)
    private String commandType;

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ActionStatus status;

    @Column(name = "result_json", columnDefinition = "TEXT")
    private String resultJson;

    protected AssistantAction() { }

    public AssistantAction(User createdBy, String prompt, String commandType, String payloadJson) {
        this.createdBy = createdBy;
        this.prompt = prompt;
        this.commandType = commandType;
        this.payloadJson = payloadJson;
        this.status = ActionStatus.PENDING;
    }

    public User getCreatedBy() { return createdBy; }
    public String getPrompt() { return prompt; }
    public String getCommandType() { return commandType; }
    public String getPayloadJson() { return payloadJson; }
    public ActionStatus getStatus() { return status; }
    public String getResultJson() { return resultJson; }

    public void transitionTo(ActionStatus newStatus) {
        this.status = newStatus;
    }

    public void setResultJson(String resultJson) {
        this.resultJson = resultJson;
    }
}
