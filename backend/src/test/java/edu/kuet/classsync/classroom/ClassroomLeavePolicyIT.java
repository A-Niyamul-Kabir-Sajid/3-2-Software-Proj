package edu.kuet.classsync.classroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.upload.drive.ClassroomDriveConnection;
import edu.kuet.classsync.upload.drive.ClassroomDriveConnectionRepository;
import edu.kuet.classsync.upload.drive.DriveConnectionStatus;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class ClassroomLeavePolicyIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAuthHelper auth;
    @Autowired ClassroomRepository rooms;
    @Autowired ClassroomDriveConnectionRepository driveConnections;

    private JsonNode createRoom(String crBearer, String name) throws Exception {
        return json.readTree(mvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","role":"CR"}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private void joinAndApprove(String crBearer, long roomId, String studentKey, User student) throws Exception {
        String sBearer = auth.bearer(student);
        mvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", sBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s"}
                                """.formatted(studentKey)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/classrooms/" + roomId + "/requests/" + student.getId() + "/approve")
                        .header("Authorization", crBearer))
                .andExpect(status().isNoContent());
    }

    @Test
    void pendingStudent_canWithdrawJoinRequest() throws Exception {
        String crBearer = auth.bearer(RoleName.CR);
        JsonNode room = createRoom(crBearer, "Pending Leave Room");
        long roomId = room.get("id").asLong();

        User student = auth.createUser(RoleName.STUDENT);
        String studentBearer = auth.bearer(student);
        mvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", studentBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s"}
                                """.formatted(room.get("studentKey").asText())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved").value(false));

        mvc.perform(post("/api/v1/classrooms/" + roomId + "/leave")
                        .header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.withdrawnRequest").value(true))
                .andExpect(jsonPath("$.previousRole").value("STUDENT"));

        mvc.perform(get("/api/v1/classrooms/" + roomId + "/requests")
                        .header("Authorization", crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void approvedStudent_canLeave_andLosesAccessImmediately() throws Exception {
        String crBearer = auth.bearer(RoleName.CR);
        JsonNode room = createRoom(crBearer, "Student Leave Room");
        long roomId = room.get("id").asLong();

        User student = auth.createUser(RoleName.STUDENT);
        joinAndApprove(crBearer, roomId, room.get("studentKey").asText(), student);
        String studentBearer = auth.bearer(student);

        mvc.perform(get("/api/v1/classrooms/" + roomId).header("Authorization", studentBearer))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/classrooms/" + roomId + "/leave")
                        .header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.withdrawnRequest").value(false))
                .andExpect(jsonPath("$.previousRole").value("STUDENT"));

        mvc.perform(get("/api/v1/classrooms/" + roomId).header("Authorization", studentBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms/" + roomId + "/feed").header("Authorization", studentBearer))
                .andExpect(status().isForbidden());
    }

    @Test
    void approvedTeacher_canLeave_whileAuthoredAssignmentRemainsVisible() throws Exception {
        String crBearer = auth.bearer(RoleName.CR);
        JsonNode room = createRoom(crBearer, "Teacher Leave Room");
        long roomId = room.get("id").asLong();

        String inviteRes = mvc.perform(post("/api/v1/classrooms/" + roomId + "/teacher-invite")
                        .header("Authorization", crBearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String teacherToken = json.readTree(inviteRes).get("token").asText();

        User teacher = auth.createUser(RoleName.TEACHER);
        String teacherBearer = auth.bearer(teacher);
        mvc.perform(post("/api/v1/classrooms/teacher-invite/redeem")
                        .header("Authorization", teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s"}
                                """.formatted(teacherToken)))
                .andExpect(status().isOk());

        JsonNode createdAsg = json.readTree(mvc.perform(post("/api/v1/classrooms/" + roomId + "/assignments")
                        .header("Authorization", teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Authored Before Leave"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/v1/classrooms/" + roomId + "/assignments/" + createdAsg.get("id").asLong() + "/publish")
                        .header("Authorization", teacherBearer))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/classrooms/" + roomId + "/leave")
                        .header("Authorization", teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previousRole").value("TEACHER"));

        mvc.perform(get("/api/v1/classrooms/" + roomId).header("Authorization", teacherBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms/" + roomId + "/feed").header("Authorization", crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Authored Before Leave"));
    }

    @Test
    void soleCr_cannotLeaveWithoutSuccessorWhileOtherMembersRemain() throws Exception {
        User cr = auth.createUser(RoleName.CR);
        String crBearer = auth.bearer(cr);
        JsonNode room = createRoom(crBearer, "Sole CR Guard Room");
        long roomId = room.get("id").asLong();

        User student = auth.createUser(RoleName.STUDENT);
        joinAndApprove(crBearer, roomId, room.get("studentKey").asText(), student);

        mvc.perform(post("/api/v1/classrooms/" + roomId + "/leave")
                        .header("Authorization", crBearer))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/v1/classrooms/" + roomId).header("Authorization", crBearer))
                .andExpect(status().isOk());
    }

    @Test
    void soleCr_canLeaveByAppointingSuccessorCr_andSoloMemberCrCanLeaveDirectly() throws Exception {
        User cr = auth.createUser(RoleName.CR);
        String crBearer = auth.bearer(cr);
        JsonNode room = createRoom(crBearer, "Handover Leave Room");
        long roomId = room.get("id").asLong();

        User student = auth.createUser(RoleName.STUDENT);
        joinAndApprove(crBearer, roomId, room.get("studentKey").asText(), student);
        String studentBearer = auth.bearer(student);

        mvc.perform(post("/api/v1/classrooms/" + roomId + "/leave")
                        .header("Authorization", crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"successorEmail":"%s"}
                                """.formatted(student.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previousRole").value("CR"))
                .andExpect(jsonPath("$.successorEmail").value(student.getEmail()));

        mvc.perform(get("/api/v1/classrooms/" + roomId).header("Authorization", crBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms/" + roomId).header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room.role").value("CR"));

        // Now student is sole member and sole CR — can leave directly
        mvc.perform(post("/api/v1/classrooms/" + roomId + "/leave")
                        .header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previousRole").value("CR"));
        mvc.perform(get("/api/v1/classrooms/" + roomId).header("Authorization", studentBearer))
                .andExpect(status().isForbidden());
    }

    @Test
    void departingCrDriveOwner_transitionsDriveConnectionToHandoverRequired() throws Exception {
        User cr1 = auth.createUser(RoleName.CR);
        String cr1Bearer = auth.bearer(cr1);
        JsonNode room = createRoom(cr1Bearer, "Drive Handover Room");
        long roomId = room.get("id").asLong();

        User cr2 = auth.createUser(RoleName.STUDENT);
        joinAndApprove(cr1Bearer, roomId, room.get("studentKey").asText(), cr2);
        mvc.perform(post("/api/v1/classrooms/" + roomId + "/representatives")
                        .header("Authorization", cr1Bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}
                                """.formatted(cr2.getEmail())))
                .andExpect(status().isNoContent());

        Classroom entity = rooms.findById(roomId).orElseThrow();
        ClassroomDriveConnection conn = new ClassroomDriveConnection(
                entity, cr1, "cr1@drive.local", "encrypted-secret",
                "https://www.googleapis.com/auth/drive.file",
                DriveConnectionStatus.CONNECTED, Instant.now());
        conn.setFolder("folder-123", "ClassSync Demo Folder");
        driveConnections.saveAndFlush(conn);

        mvc.perform(post("/api/v1/classrooms/" + roomId + "/leave")
                        .header("Authorization", cr1Bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driveHandoverRequired").value(true));

        ClassroomDriveConnection updated = driveConnections.findByClassroomId(roomId).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(DriveConnectionStatus.HANDOVER_REQUIRED);
        assertThat(updated.getEncryptedRefreshToken()).isNull();
        assertThat(updated.getFolderId()).isEqualTo("folder-123");
    }
}

