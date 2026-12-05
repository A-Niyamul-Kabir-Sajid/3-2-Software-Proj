package edu.kuet.classsync.classroom.feed;

import edu.kuet.classsync.poll.PollResponse;
import java.util.List;

/** Teacher/CR personal authoring workspace ("My teaching") showing only the caller's own items. */
public record MyTeachingResponse(
        List<ClassroomAssignmentResponse> assignments,
        List<ClassroomFormResponse> forms,
        List<ClassroomNoticeResponse> notices,
        List<PollResponse> polls) { }
