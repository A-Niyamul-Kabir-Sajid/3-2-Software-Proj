package edu.kuet.classsync.upload.drive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.classroom.ClassroomMemberRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.upload.entity.Attachment;
import edu.kuet.classsync.upload.entity.StorageType;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class ClassroomDriveStorageIT {

    @TestConfiguration
    static class FakeDriveConfig {
        @Bean
        @Primary
        FakeGoogleDriveClient fakeGoogleDriveClient() {
            return new FakeGoogleDriveClient();
        }
    }

    static class FakeGoogleDriveClient implements GoogleDriveClient {
        record StoredDriveObj(String fileId, String folderId, String name, byte[] bytes) { }

        final Map<String, String> codeToAccount = new ConcurrentHashMap<>();
        final Set<String> revokedRefreshTokens = ConcurrentHashMap.newKeySet();
        final Map<String, DriveFolder> folders = new ConcurrentHashMap<>();
        final Map<String, StoredDriveObj> files = new ConcurrentHashMap<>();
        final AtomicInteger transientUploadFailuresRemaining = new AtomicInteger(0);
        final AtomicInteger uploadCalls = new AtomicInteger(0);

        void reset() {
            codeToAccount.clear();
            revokedRefreshTokens.clear();
            folders.clear();
            files.clear();
            transientUploadFailuresRemaining.set(0);
            uploadCalls.set(0);
        }

        @Override
        public OAuthTokenResult exchangeAuthorizationCode(String code, String redirectUri) {
            String email = codeToAccount.getOrDefault(code, code + "@drive.test");
            return new OAuthTokenResult(
                    "rt-" + code,
                    "at-" + code,
                    email,
                    "https://www.googleapis.com/auth/drive.file");
        }

        @Override
        public String refreshAccessToken(String refreshToken) {
            if (revokedRefreshTokens.contains(refreshToken)) {
                throw new DriveAuthorizationExpiredException("Token revoked: " + refreshToken);
            }
            return "access-for-" + refreshToken;
        }

        @Override
        public DriveFolder createFolder(String accessToken, String folderName) {
            String id = "drv-fld-" + UUID.randomUUID().toString().substring(0, 6);
            DriveFolder folder = new DriveFolder(id, folderName);
            folders.put(id, folder);
            return folder;
        }

        @Override
        public List<DriveFolder> listFolders(String accessToken) {
            return new ArrayList<>(folders.values());
        }

        @Override
        public DriveFolder getFolder(String accessToken, String folderId) {
            DriveFolder f = folders.get(folderId);
            if (f == null) {
                throw new IllegalArgumentException("Folder missing: " + folderId);
            }
            return f;
        }

        @Override
        public DriveUploadedFile uploadFile(
                String accessToken, String folderId, String fileName, String contentType, byte[] content) {
            uploadCalls.incrementAndGet();
            if (transientUploadFailuresRemaining.getAndUpdate(v -> v > 0 ? v - 1 : 0) > 0) {
                throw new DriveTransientException("Simulated Drive 503");
            }
            String fileId = "drv-file-" + UUID.randomUUID().toString().substring(0, 6);
            files.put(fileId, new StoredDriveObj(fileId, folderId, fileName, content.clone()));
            return new DriveUploadedFile(fileId, folderId, fileName, content.length);
        }

        @Override
        public byte[] downloadFile(String accessToken, String providerFileId) {
            StoredDriveObj obj = files.get(providerFileId);
            if (obj == null) {
                throw new DriveTransientException("Missing Drive object " + providerFileId);
            }
            return obj.bytes();
        }

        @Override
        public void deleteFile(String accessToken, String providerFileId) {
            files.remove(providerFileId);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAuthHelper auth;
    @Autowired FakeGoogleDriveClient fakeDrive;
    @Autowired ClassroomDriveConnectionRepository connectionRepository;
    @Autowired DriveOAuthStateRepository stateRepository;
    @Autowired AttachmentRepository attachmentRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired ClassroomMemberRepository memberRepository;

    @BeforeEach
    void init() {
        fakeDrive.reset();
    }

    @AfterEach
    void cleanup() {
        assignmentRepository.deleteAll();
        attachmentRepository.deleteAll();
        stateRepository.deleteAll();
        connectionRepository.deleteAll();
    }

    @Test
    void twoClassroomsUploadToRespectiveFolders_andCrossRoomDownloadIsDenied() throws Exception {
        RoomSetup r1 = createRoomWithStaffAndStudent("Room1");
        RoomSetup r2 = createRoomWithStaffAndStudent("Room2");

        String f1 = connectAndCreateFolder(r1.roomId(), r1.crBearer(), "code-cr1", "cr1@drive.test", "Folder-Room1");
        String f2 = connectAndCreateFolder(r2.roomId(), r2.crBearer(), "code-cr2", "cr2@drive.test", "Folder-Room2");

        // Verify refresh token is encrypted in DB and never leaked in API status
        ClassroomDriveConnection conn1 = connectionRepository.findByClassroomId(r1.roomId()).orElseThrow();
        assertThat(conn1.getEncryptedRefreshToken()).startsWith("v1:");
        assertThat(conn1.getEncryptedRefreshToken()).doesNotContain("rt-code-cr1");
        assertThat(conn1.getGrantedScope()).isEqualTo("https://www.googleapis.com/auth/drive.file");

        mvc.perform(get("/api/v1/classrooms/" + r1.roomId() + "/storage/google-drive")
                        .header(HttpHeaders.AUTHORIZATION, r1.studentBearer()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms/" + r1.roomId() + "/storage/google-drive")
                        .header(HttpHeaders.AUTHORIZATION, r1.teacherBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.oauthConfigured").value(true))
                .andExpect(jsonPath("$.redirectUri").value(containsString("/drive-callback.html")))
                .andExpect(jsonPath("$.status").value("CONNECTED"))
                .andExpect(jsonPath("$.folderId").value(f1))
                .andExpect(content().string(not(containsString("rt-code-cr1"))))
                .andExpect(content().string(not(containsString("encryptedRefreshToken"))));

        // Upload into Room 1 and attach to an assignment -> lands in Folder-Room1
        byte[] bytes1 = "room-1-lab-sheet".getBytes(StandardCharsets.UTF_8);
        long att1Id = uploadFile(r1.roomId(), r1.teacherBearer(), "lab1.pdf", bytes1, null);
        mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, r1.teacherBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Room1 Lab","attachmentId":%d}""".formatted(att1Id)))
                .andExpect(status().isCreated());

        // Upload into Room 2 -> lands in Folder-Room2
        byte[] bytes2 = "room-2-notes".getBytes(StandardCharsets.UTF_8);
        long att2Id = uploadFile(r2.roomId(), r2.teacherBearer(), "notes2.pdf", bytes2, null);

        Attachment att1 = attachmentRepository.findById(att1Id).orElseThrow();
        Attachment att2 = attachmentRepository.findById(att2Id).orElseThrow();
        assertThat(att1.getStorageType()).isEqualTo(StorageType.GOOGLE_DRIVE);
        assertThat(att1.getProviderFolderId()).isEqualTo(f1);
        assertThat(att1.getParentItemType()).isEqualTo("ASSIGNMENT");
        assertThat(att1.getParentItemId()).isNotNull();
        assertThat(att2.getProviderFolderId()).isEqualTo(f2);
        assertThat(fakeDrive.files.get(att1.getProviderFileId()).folderId()).isEqualTo(f1);
        assertThat(fakeDrive.files.get(att2.getProviderFileId()).folderId()).isEqualTo(f2);

        // Room 1 student downloads Room 1 file; Room 2 student is denied on Room 1 file & cross-room file ID
        mvc.perform(get("/api/v1/classrooms/" + r1.roomId() + "/files/" + att1Id)
                        .header(HttpHeaders.AUTHORIZATION, r1.studentBearer()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(bytes1));

        mvc.perform(get("/api/v1/classrooms/" + r1.roomId() + "/files/" + att1Id)
                        .header(HttpHeaders.AUTHORIZATION, r2.studentBearer()))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/classrooms/" + r2.roomId() + "/files/" + att1Id)
                        .header(HttpHeaders.AUTHORIZATION, r2.studentBearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void folderChangePreservesExistingFiles_andDetachReattachExplainsDriveEffect() throws Exception {
        RoomSetup r1 = createRoomWithStaffAndStudent("RoomSwitch");
        String folderV1 = connectAndCreateFolder(r1.roomId(), r1.crBearer(), "code-v1", "cr@drive.test", "Folder-V1");

        byte[] v1Bytes = "file-in-v1".getBytes(StandardCharsets.UTF_8);
        long attV1Id = uploadFile(r1.roomId(), r1.teacherBearer(), "v1.pdf", v1Bytes, null);

        // Create and switch default folder to Folder-V2
        mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/storage/google-drive/folders")
                        .header(HttpHeaders.AUTHORIZATION, r1.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Folder-V2"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folderName").value("Folder-V2"));
        String folderV2 = connectionRepository.findByClassroomId(r1.roomId()).orElseThrow().getFolderId();
        assertThat(folderV2).isNotEqualTo(folderV1);

        // New upload goes to Folder-V2 while old attachment retains Folder-V1 and remains downloadable
        long attV2Id = uploadFile(r1.roomId(), r1.teacherBearer(), "v2.pdf", "file-in-v2".getBytes(StandardCharsets.UTF_8), null);
        assertThat(attachmentRepository.findById(attV1Id).orElseThrow().getProviderFolderId()).isEqualTo(folderV1);
        assertThat(attachmentRepository.findById(attV2Id).orElseThrow().getProviderFolderId()).isEqualTo(folderV2);
        mvc.perform(get("/api/v1/classrooms/" + r1.roomId() + "/files/" + attV1Id)
                        .header(HttpHeaders.AUTHORIZATION, r1.studentBearer()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(v1Bytes));

        // Teacher attaches file V1 to an assignment, CR cannot detach (403 authorship), Teacher detaches & undoes
        String createdAsg = mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, r1.teacherBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Detach Test","attachmentId":%d}""".formatted(attV1Id)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long asgId = json.readTree(createdAsg).get("id").asLong();

        mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/assignments/" + asgId + "/attachment/detach")
                        .header(HttpHeaders.AUTHORIZATION, r1.crBearer()))
                .andExpect(status().isForbidden());

        String providerIdBefore = attachmentRepository.findById(attV1Id).orElseThrow().getProviderFileId();
        int uploadsBefore = fakeDrive.uploadCalls.get();

        mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/assignments/" + asgId + "/attachment/detach")
                        .header(HttpHeaders.AUTHORIZATION, r1.teacherBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driveFileDeleted").value(false))
                .andExpect(jsonPath("$.providerFileId").value(providerIdBefore))
                .andExpect(jsonPath("$.explanation").value(containsString("NOT deleted")));
        assertThat(fakeDrive.files).containsKey(providerIdBefore);

        // Undo detach (reattach) restores attachment without duplicating Drive file
        mvc.perform(post("/api/v1/classrooms/" + r1.roomId() + "/assignments/" + asgId + "/attachment/reattach/" + attV1Id)
                        .header(HttpHeaders.AUTHORIZATION, r1.teacherBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attachment.id").value(attV1Id));
        assertThat(fakeDrive.uploadCalls.get()).isEqualTo(uploadsBefore);
    }

    @Test
    void failedUploadsRetriesIdempotencyExpiredAuthReconnectAndCrHandover() throws Exception {
        RoomSetup r = createRoomWithStaffAndStudent("RoomLifecycle");
        String folderId = connectAndCreateFolder(r.roomId(), r.crBearer(), "code-init", "cr1@drive.test", "MainFolder");

        // Non-CR cannot authorize Drive or switch folders
        mvc.perform(post("/api/v1/classrooms/" + r.roomId() + "/storage/google-drive/authorize")
                        .header(HttpHeaders.AUTHORIZATION, r.teacherBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"mode":"CONNECT"}"""))
                .andExpect(status().isForbidden());

        // 1. Transient failure on first attempt succeeds automatically on retry; idempotency prevents duplicate uploads
        fakeDrive.transientUploadFailuresRemaining.set(1);
        byte[] content = "retry-safe-pdf".getBytes(StandardCharsets.UTF_8);
        String idemKey = "upload-idem-" + UUID.randomUUID();
        long attId1 = uploadFile(r.roomId(), r.teacherBearer(), "retry.pdf", content, idemKey);
        int filesInDriveAfterUpload = fakeDrive.files.size();

        long attId2 = uploadFile(r.roomId(), r.teacherBearer(), "retry.pdf", content, idemKey);
        assertThat(attId2).isEqualTo(attId1);
        assertThat(fakeDrive.files.size()).isEqualTo(filesInDriveAfterUpload);

        // 2. Persistent transient failure returns 503 and creates zero Attachment rows
        long countBefore = attachmentRepository.count();
        fakeDrive.transientUploadFailuresRemaining.set(5);
        mvc.perform(multipart("/api/v1/classrooms/" + r.roomId() + "/files")
                        .file(new MockMultipartFile("file", "fail.pdf", "application/pdf", content))
                        .header(HttpHeaders.AUTHORIZATION, r.teacherBearer()))
                .andExpect(status().isServiceUnavailable());
        assertThat(attachmentRepository.count()).isEqualTo(countBefore);

        // 3. Expired refresh token marks connection EXPIRED (persisted via REQUIRES_NEW) and blocks download/upload
        fakeDrive.revokedRefreshTokens.add("rt-code-init");
        mvc.perform(get("/api/v1/classrooms/" + r.roomId() + "/files/" + attId1)
                        .header(HttpHeaders.AUTHORIZATION, r.studentBearer()))
                .andExpect(status().isConflict());
        assertThat(connectionRepository.findByClassroomId(r.roomId()).orElseThrow().getStatus())
                .isEqualTo(DriveConnectionStatus.EXPIRED);

        // 4. Reconnect restores access & preserves existing folder + files without duplicating files
        authorizeAndCallback(r.roomId(), r.crBearer(), "RECONNECT", "code-reconn", "cr1@drive.test");
        ClassroomDriveConnection afterReconn = connectionRepository.findByClassroomId(r.roomId()).orElseThrow();
        assertThat(afterReconn.getStatus()).isEqualTo(DriveConnectionStatus.CONNECTED);
        assertThat(afterReconn.getFolderId()).isEqualTo(folderId);
        assertThat(fakeDrive.files.size()).isEqualTo(filesInDriveAfterUpload);

        mvc.perform(get("/api/v1/classrooms/" + r.roomId() + "/files/" + attId1)
                        .header(HttpHeaders.AUTHORIZATION, r.studentBearer()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(content));

        // 5. CR handover to second CR transfers ownerUser and keeps uploads + downloads working
        User cr2 = auth.createUser(RoleName.STUDENT);
        String cr2Bearer = auth.bearer(cr2);
        joinAndApprove(r.roomId(), r.studentKey(), r.crBearer(), cr2, cr2Bearer);
        mvc.perform(post("/api/v1/classrooms/" + r.roomId() + "/representatives")
                        .header(HttpHeaders.AUTHORIZATION, r.crBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}""".formatted(cr2.getEmail())))
                .andExpect(status().isNoContent());

        authorizeAndCallback(r.roomId(), cr2Bearer, "HANDOVER", "code-cr2", "cr2@drive.test");
        ClassroomDriveConnection handedOver = connectionRepository.findByClassroomId(r.roomId()).orElseThrow();
        assertThat(handedOver.getOwnerUser().getId()).isEqualTo(cr2.getId());
        assertThat(handedOver.getFolderId()).isEqualTo(folderId);
        assertThat(handedOver.getStatus()).isEqualTo(DriveConnectionStatus.CONNECTED);

        long afterHandoverId = uploadFile(r.roomId(), cr2Bearer, "handover.pdf", "by-cr2".getBytes(StandardCharsets.UTF_8), null);
        assertThat(attachmentRepository.findById(afterHandoverId).orElseThrow().getProviderFolderId()).isEqualTo(folderId);
    }

    // ---- Fixtures ----

    private record RoomSetup(
            long roomId, String studentKey,
            User cr, String crBearer,
            User teacher, String teacherBearer,
            User student, String studentBearer) { }

    private RoomSetup createRoomWithStaffAndStudent(String prefix) throws Exception {
        User cr = auth.createUser(RoleName.STUDENT);
        String crBearer = auth.bearer(cr);
        String body = mvc.perform(post("/api/v1/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","role":"CR"}""".formatted(prefix + "-" + shortId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode room = json.readTree(body);
        long roomId = room.get("id").asLong();
        String studentKey = room.get("studentKey").asText();

        User teacher = auth.createUser(RoleName.TEACHER);
        String teacherBearer = auth.bearer(teacher);
        String inv = mvc.perform(post("/api/v1/classrooms/" + roomId + "/teacher-invite")
                        .header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = json.readTree(inv).get("token").asText();
        mvc.perform(post("/api/v1/classrooms/teacher-invite/redeem")
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s"}""".formatted(token)))
                .andExpect(status().isOk());

        User student = auth.createUser(RoleName.STUDENT);
        String studentBearer = auth.bearer(student);
        joinAndApprove(roomId, studentKey, crBearer, student, studentBearer);

        return new RoomSetup(roomId, studentKey, cr, crBearer, teacher, teacherBearer, student, studentBearer);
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

    private String connectAndCreateFolder(long roomId, String crBearer, String code, String email, String folderName)
            throws Exception {
        authorizeAndCallback(roomId, crBearer, "CONNECT", code, email);
        String folderRes = mvc.perform(post("/api/v1/classrooms/" + roomId + "/storage/google-drive/folders")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s"}""".formatted(folderName)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(folderRes).get("folderId").asText();
    }

    private void authorizeAndCallback(long roomId, String crBearer, String mode, String code, String email)
            throws Exception {
        fakeDrive.codeToAccount.put(code, email);
        String authRes = mvc.perform(post("/api/v1/classrooms/" + roomId + "/storage/google-drive/authorize")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"mode":"%s"}""".formatted(mode)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("https://www.googleapis.com/auth/drive.file"))
                .andReturn().getResponse().getContentAsString();
        String state = json.readTree(authRes).get("state").asText();

        mvc.perform(post("/api/v1/classrooms/" + roomId + "/storage/google-drive/callback")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","state":"%s"}""".formatted(code, state)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONNECTED"));
    }

    private long uploadFile(long roomId, String bearer, String fileName, byte[] bytes, String idempotencyKey)
            throws Exception {
        var req = multipart("/api/v1/classrooms/" + roomId + "/files")
                .file(new MockMultipartFile("file", fileName, "application/pdf", bytes))
                .header(HttpHeaders.AUTHORIZATION, bearer);
        if (idempotencyKey != null) {
            req.header("Idempotency-Key", idempotencyKey);
        }
        String res = mvc.perform(req)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 6);
    }
}
