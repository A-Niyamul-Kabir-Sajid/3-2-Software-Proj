package edu.kuet.classsync.comment.discussion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.assignment.entity.Assignment;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomMemberRepository;
import edu.kuet.classsync.classroom.feed.PostReferenceRepository;
import edu.kuet.classsync.comment.entity.Comment;
import edu.kuet.classsync.comment.entity.CommentVisibility;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class ClassroomDiscussionControllerIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAuthHelper auth;
    @Autowired ClassroomMemberRepository memberRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired SubmissionRepository submissionRepository;
    @Autowired CommentRepository commentRepository;
    @Autowired PostReferenceRepository referenceRepository;

    @AfterEach
    void cleanup() {
        assignmentRepository.findAll().forEach(a -> commentRepository.clearParentsByAssignmentId(a.getId()));
        commentRepository.deleteAll();
        referenceRepository.deleteAll();
        submissionRepository.deleteAll();
        assignmentRepository.deleteAll();
    }

    @Test
    void threadedPublicPrivateNarrowerPrivate_endToEndAndOneClickTeacherPrivate() throws Exception {
        RoomFixture fx = createRoomWithMembers();
        long asgId = createPublishedAssignment(fx.roomId(), fx.teacherBearer(), "Thread Assignment");
        String discBase = "/api/v1/classrooms/" + fx.roomId() + "/assignments/" + asgId;

        // Recipients endpoint marks assignment author clearly
        mvc.perform(get(discBase + "/discussion/recipients")
                        .header(HttpHeaders.AUTHORIZATION, fx.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[?(@.assignmentAuthor == true)].id").value(hasItem(fx.teacher().getId().intValue())));

        // 1. Public root by Teacher
        String pubJson = mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.teacherBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"Public root prompt","visibility":"PUBLIC"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andReturn().getResponse().getContentAsString();
        long pubId = json.readTree(pubJson).get("id").asLong();

        // 2. Private reply on public root addressed to Ana, Ben, and Chen (excluding Teacher & CR)
        String privThreeJson = mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Group check for Ana Ben Chen","visibility":"PRIVATE","recipientIds":[%d,%d]}"""
                                .formatted(pubId, fx.ben().getId(), fx.chen().getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.parentId").value(pubId))
                .andExpect(jsonPath("$.recipients.length()").value(3))
                .andReturn().getResponse().getContentAsString();
        long privThreeId = json.readTree(privThreeJson).get("id").asLong();

        // 3. Ben replies more narrowly ONLY to Ana and Ben (excluding Chen)
        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.benBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Just Ana and Ben follow-up","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(privThreeId, fx.ana().getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.parentId").value(privThreeId))
                .andExpect(jsonPath("$.recipients.length()").value(2));

        // 4. Ana uses one-click "Private to assignment teacher" on pubRoot
        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Question only for assignment teacher","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(pubId, fx.teacher().getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.recipients.length()").value(2));

        // Ana sees all 4 comments (totalVisibleCount = 4, root visibleReplyCount = 3)
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(4))
                .andExpect(jsonPath("$.comments[0].visibleReplyCount").value(3))
                .andExpect(jsonPath("$.comments[0].replies[0].replies[0].text").value("Just Ana and Ben follow-up"));

        // Ben sees pubRoot + privThree + narrowerTwo (3 comments; does not see Ana->Teacher)
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.benBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(3))
                .andExpect(jsonPath("$.comments[0].visibleReplyCount").value(2))
                .andExpect(jsonPath("$..text", not(hasItem("Question only for assignment teacher"))));

        // Chen sees pubRoot + privThree (2 comments; does NOT see narrowerTwo)
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.chenBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(2))
                .andExpect(jsonPath("$.comments[0].visibleReplyCount").value(1))
                .andExpect(jsonPath("$.comments[0].replies[0].visibleReplyCount").value(0))
                .andExpect(jsonPath("$.comments[0].replies[0].replies.length()").value(0));

        // Assignment teacher sees pubRoot + Ana->Teacher (2), NOT Ana/Ben/Chen private thread!
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.teacherBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(2))
                .andExpect(jsonPath("$.comments[0].visibleReplyCount").value(1))
                .andExpect(jsonPath("$..text", not(hasItem("Group check for Ana Ben Chen"))));

        // CR sees ONLY pubRoot (1) and assignment preview count = 1 (filtered per viewer!)
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(1));
        mvc.perform(get("/api/v1/classrooms/" + fx.roomId() + "/assignments/" + asgId)
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visibleCommentCount").value(1));

        // Search never leaks hidden reply text
        mvc.perform(get(discBase + "/comments?q=follow-up").header(HttpHeaders.AUTHORIZATION, fx.chenBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(0));
        mvc.perform(get(discBase + "/comments?q=follow-up").header(HttpHeaders.AUTHORIZATION, fx.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(3));
    }

    @Test
    void narrowingRules_rejectPrivateToPublicOutsiderAndHiddenParent() throws Exception {
        RoomFixture fx = createRoomWithMembers();
        long asgId = createPublishedAssignment(fx.roomId(), fx.teacherBearer(), "Narrowing Assignment");
        String discBase = "/api/v1/classrooms/" + fx.roomId() + "/assignments/" + asgId;

        String privJson = mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"Private to Ana & Ben","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(fx.ben().getId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long privId = json.readTree(privJson).get("id").asLong();

        // Private -> Public reply rejected
        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.benBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Public escape","visibility":"PUBLIC"}""".formatted(privId)))
                .andExpect(status().isBadRequest());

        // Adding outsider Chen rejected
        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.benBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Add Chen","visibility":"PRIVATE","recipientIds":[%d,%d]}"""
                                .formatted(privId, fx.ana().getId(), fx.chen().getId())))
                .andExpect(status().isBadRequest());

        // Adding assignment Teacher who is outside parent audience rejected
        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.benBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Add Teacher","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(privId, fx.teacher().getId())))
                .andExpect(status().isBadRequest());

        // Excluded assignment Teacher trying to reply directly to privId -> 403 Forbidden
        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.teacherBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Sneak in","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(privId, fx.ana().getId())))
                .andExpect(status().isForbidden());
    }

    @Test
    void membershipRemoval_revokesDiscussionAccessAndCrossRoomDenied() throws Exception {
        RoomFixture fx = createRoomWithMembers();
        long asgId = createPublishedAssignment(fx.roomId(), fx.teacherBearer(), "Membership Assignment");
        String discBase = "/api/v1/classrooms/" + fx.roomId() + "/assignments/" + asgId;

        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"Ana & Ben only","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(fx.ben().getId())))
                .andExpect(status().isCreated());

        // Remove Ben from classroom membership
        ClassroomMember benMembership = memberRepository.findByRoomIdAndUserId(fx.roomId(), fx.ben().getId()).orElseThrow();
        memberRepository.delete(benMembership);

        // Ben immediately loses access (403)
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.benBearer()))
                .andExpect(status().isForbidden());

        // Ana can no longer address Ben (400) and Ben disappears from eligible recipients
        mvc.perform(get(discBase + "/discussion/recipients").header(HttpHeaders.AUTHORIZATION, fx.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(fx.ben().getId().intValue()))));

        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"Try removed member","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(fx.ben().getId())))
                .andExpect(status().isBadRequest());

        // User in a separate classroom cannot access this room's discussion (403)
        User outsider = auth.createUser(RoleName.STUDENT);
        String outsiderBearer = auth.bearer(outsider);
        createCrRoom(outsiderBearer, "OtherRoom-" + shortId());
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, outsiderBearer))
                .andExpect(status().isForbidden());
    }

    @Test
    void migratedLegacyTeacherOnlyComment_preservesExplicitRecipientsAndEnforcesNarrowing() throws Exception {
        RoomFixture fx = createRoomWithMembers();
        long asgId = createPublishedAssignment(fx.roomId(), fx.teacherBearer(), "Migrated Legacy Thread");
        String discBase = "/api/v1/classrooms/" + fx.roomId() + "/assignments/" + asgId;

        Classroom room = memberRepository.findByRoomIdAndUserId(fx.roomId(), fx.ana().getId())
                .orElseThrow().getRoom();
        Assignment assignment = assignmentRepository.findById(asgId).orElseThrow();

        // Simulate V013 migrated legacy TEACHER_ONLY comment with explicit recipients (Ana + Teacher)
        Comment migrated = commentRepository.save(new Comment(
                room, assignment, null, fx.ana(),
                "Legacy teacher-only question", CommentVisibility.TEACHER_ONLY,
                List.of(fx.ana(), fx.teacher())));

        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(1));
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.teacherBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(1));

        // Peer Ben and CR do NOT see migrated TEACHER_ONLY comment
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.benBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(0));
        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(0));

        // Replying PUBLIC to migrated TEACHER_ONLY comment is rejected (400)
        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.teacherBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Try public reply","visibility":"PUBLIC"}"""
                                .formatted(migrated.getId())))
                .andExpect(status().isBadRequest());

        // Teacher can reply privately to Ana on that migrated thread
        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.teacherBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Teacher reply","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(migrated.getId(), fx.ana().getId())))
                .andExpect(status().isCreated());
    }

    @Test
    void deleteCommentAndAssignmentWithNestedThread_cleansUpCleanly() throws Exception {
        RoomFixture fx = createRoomWithMembers();
        long asgId = createPublishedAssignment(fx.roomId(), fx.teacherBearer(), "Cleanup Assignment");
        String discBase = "/api/v1/classrooms/" + fx.roomId() + "/assignments/" + asgId;

        String rootJson = mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"Root by Ana","visibility":"PUBLIC"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long rootId = json.readTree(rootJson).get("id").asLong();

        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.benBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Private reply","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(rootId, fx.ana().getId())))
                .andExpect(status().isCreated());

        // CR and Teacher cannot delete Ana's comment (author-only)
        mvc.perform(delete("/api/v1/classrooms/" + fx.roomId() + "/comments/" + rootId)
                        .header(HttpHeaders.AUTHORIZATION, fx.crBearer()))
                .andExpect(status().isForbidden());

        // Author Ana deletes root, cleanly cascading nested reply
        mvc.perform(delete("/api/v1/classrooms/" + fx.roomId() + "/comments/" + rootId)
                        .header(HttpHeaders.AUTHORIZATION, fx.anaBearer()))
                .andExpect(status().isNoContent());

        mvc.perform(get(discBase + "/comments").header(HttpHeaders.AUTHORIZATION, fx.anaBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisibleCount").value(0));

        // Recreate a nested thread and verify deleting the whole assignment cleans up cleanly
        String p2 = mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.teacherBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"Before delete","visibility":"PUBLIC"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long p2Id = json.readTree(p2).get("id").asLong();
        mvc.perform(post(discBase + "/comments")
                        .header(HttpHeaders.AUTHORIZATION, fx.anaBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":%d,"text":"Child before delete","visibility":"PRIVATE","recipientIds":[%d]}"""
                                .formatted(p2Id, fx.teacher().getId())))
                .andExpect(status().isCreated());

        mvc.perform(delete("/api/v1/classrooms/" + fx.roomId() + "/assignments/" + asgId)
                        .header(HttpHeaders.AUTHORIZATION, fx.teacherBearer()))
                .andExpect(status().isNoContent());
        assertThat(commentRepository.count()).isZero();
    }

    private record RoomFixture(
            long roomId,
            User cr, String crBearer,
            User teacher, String teacherBearer,
            User ana, String anaBearer,
            User ben, String benBearer,
            User chen, String chenBearer) { }

    private RoomFixture createRoomWithMembers() throws Exception {
        User cr = auth.createUser(RoleName.STUDENT);
        String crBearer = auth.bearer(cr);
        JsonNode room = createCrRoom(crBearer, "DiscRoom-" + shortId());
        long roomId = room.get("id").asLong();
        String studentKey = room.get("studentKey").asText();

        User teacher = auth.createUser(RoleName.TEACHER);
        String teacherBearer = auth.bearer(teacher);
        String inviteJson = mvc.perform(post("/api/v1/classrooms/" + roomId + "/teacher-invite")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String inviteToken = json.readTree(inviteJson).get("token").asText();
        mvc.perform(post("/api/v1/classrooms/teacher-invite/redeem")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s"}""".formatted(inviteToken)))
                .andExpect(status().isOk());

        User ana = auth.createUser(RoleName.STUDENT);
        String anaBearer = auth.bearer(ana);
        joinAndApprove(roomId, studentKey, crBearer, ana, anaBearer);

        User ben = auth.createUser(RoleName.STUDENT);
        String benBearer = auth.bearer(ben);
        joinAndApprove(roomId, studentKey, crBearer, ben, benBearer);

        User chen = auth.createUser(RoleName.STUDENT);
        String chenBearer = auth.bearer(chen);
        joinAndApprove(roomId, studentKey, crBearer, chen, chenBearer);

        return new RoomFixture(roomId, cr, crBearer, teacher, teacherBearer, ana, anaBearer, ben, benBearer, chen, chenBearer);
    }

    private JsonNode createCrRoom(String bearer, String name) throws Exception {
        String body = mvc.perform(post("/api/v1/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","role":"CR"}""".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private void joinAndApprove(long roomId, String studentKey, String crBearer, User student, String studentBearer)
            throws Exception {
        mvc.perform(post("/api/v1/classrooms/join")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s"}""".formatted(studentKey)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/classrooms/" + roomId + "/requests/" + student.getId() + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isNoContent());
    }

    private long createPublishedAssignment(long roomId, String teacherBearer, String title) throws Exception {
        String created = mvc.perform(post("/api/v1/classrooms/" + roomId + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"%s","description":"Discuss here"}""".formatted(title)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long asgId = json.readTree(created).get("id").asLong();
        mvc.perform(post("/api/v1/classrooms/" + roomId + "/assignments/" + asgId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk());
        return asgId;
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 6);
    }
}
