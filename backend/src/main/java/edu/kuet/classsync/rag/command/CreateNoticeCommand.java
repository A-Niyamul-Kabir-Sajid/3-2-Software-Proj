package edu.kuet.classsync.rag.command;

import edu.kuet.classsync.notice.dto.NoticeRequest;
import edu.kuet.classsync.notice.dto.NoticeResponse;
import edu.kuet.classsync.notice.service.NoticeService;

public class CreateNoticeCommand implements AssistantCommand {

    public static final String TYPE = "CREATE_NOTICE";

    private final NoticeService noticeService;
    private final NoticeRequest request;
    private Long createdNoticeId;

    public CreateNoticeCommand(NoticeService noticeService, NoticeRequest request, Long createdNoticeId) {
        this.noticeService = noticeService;
        this.request = request;
        this.createdNoticeId = createdNoticeId;
    }

    @Override public String type() { return TYPE; }
    @Override public String summary() { return "Post notice: " + request.title(); }
    @Override public Object before() { return null; }
    @Override public Object after() { return new NoticePreview(request.title(), request.body()); }
    @Override public Object payload() { return new NoticeCommandPayload(request.title(), request.body(), request.pinned()); }

    @Override
    public Object execute() {
        NoticeResponse created = noticeService.create(request);
        createdNoticeId = created.id();
        return created;
    }

    @Override
    public void undo() {
        if (createdNoticeId == null) {
            throw new IllegalStateException("Cannot undo a notice that has not been created");
        }
        noticeService.delete(createdNoticeId);
    }
}
