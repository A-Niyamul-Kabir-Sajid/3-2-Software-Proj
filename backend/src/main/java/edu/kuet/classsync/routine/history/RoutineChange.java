package edu.kuet.classsync.routine.history;

import edu.kuet.classsync.common.entity.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(indexes = {@Index(columnList="roomId,actorId"), @Index(columnList="slotId")})
public class RoutineChange extends BaseEntity {
    public enum State { APPLIED, UNDONE, SUPERSEDED }
    @Column(nullable=false) public java.util.UUID operationId;
    @Column(nullable=false) public Long roomId;
    @Column(nullable=false) public Long actorId;
    public Long sectionId;
    @Column(nullable=false) public Long slotId;
    @Column(length=250) public String summary;
    @Column(columnDefinition="TEXT") public String beforeJson;
    @Column(columnDefinition="TEXT") public String afterJson;
    @Enumerated(EnumType.STRING) @Column(nullable=false) public State state = State.APPLIED;
    @Version public long revision;
}
