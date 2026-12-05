package edu.kuet.classsync.rag.action;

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
import java.util.UUID;

@Entity
@Table(name = "assistant_actions")
public class AssistantAction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false)
    private User createdBy;

    @Column(nullable = false, length = 2000)
    private String prompt;

    @Column(name = "command_type", nullable = false, length = 80)
    private String commandType;

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    @Column(name = "preview_hash", length = 64)
    private String previewHash;

    @Column(name = "version_snapshot_json", columnDefinition = "TEXT")
    private String versionSnapshotJson;

    @Column(name = "operation_id")
    private UUID operationId;

    @Column(nullable = false)
    private long revision = 0L;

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

    public Classroom getClassroom() { return classroom; }
    public User getCreatedBy() { return createdBy; }
    public String getPrompt() { return prompt; }
    public String getCommandType() { return commandType; }
    public String getPayloadJson() { return payloadJson; }
    public String getPreviewHash() { return previewHash; }
    public String getVersionSnapshotJson() { return versionSnapshotJson; }
    public UUID getOperationId() { return operationId; }
    public long getRevision() { return revision; }
    public ActionStatus getStatus() { return status; }
    public String getResultJson() { return resultJson; }

    public void setClassroom(Classroom classroom) { this.classroom = classroom; }
    public void setPayloadJson(String payloadJson) { this.payloadJson = payloadJson; }
    public void setPreviewHash(String previewHash) { this.previewHash = previewHash; }
    public void setVersionSnapshotJson(String versionSnapshotJson) { this.versionSnapshotJson = versionSnapshotJson; }
    public void setOperationId(UUID operationId) { this.operationId = operationId; }
    public void bumpRevision() { this.revision++; }

    public void transitionTo(ActionStatus newStatus) {
        this.status = newStatus;
    }

    public void setResultJson(String resultJson) {
        this.resultJson = resultJson;
    }
}
