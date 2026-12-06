package edu.kuet.classsync.upload.drive;

import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ServiceUnavailableException;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.AuthorizeResponse;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.DriveStorageStatusResponse;
import edu.kuet.classsync.upload.drive.GoogleDriveClient.DriveFolder;
import edu.kuet.classsync.upload.drive.GoogleDriveClient.OAuthTokenResult;
import edu.kuet.classsync.user.entity.RoleName;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages per-classroom Google Drive OAuth connections, CR handover, reconnects, and folder selection
 * for Settings -> Storage -> Google Drive.
 */
@Service
public class ClassroomDriveService {

    public static final String SHARING_BOUNDARY_NOTICE =
            "Downloads through ClassSync require active classroom membership. "
                    + "Any sharing granted directly inside Google Drive is managed separately by the Drive owner.";

    private final ClassroomService classrooms;
    private final ClassroomDriveConnectionRepository connectionRepository;
    private final DriveOAuthStateRepository stateRepository;
    private final GoogleDriveClient driveClient;
    private final TokenEncryptor encryptor;
    private final ClassroomDriveStateWriter stateWriter;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String authUrl;
    private final String scope;

    public ClassroomDriveService(
            ClassroomService classrooms,
            ClassroomDriveConnectionRepository connectionRepository,
            DriveOAuthStateRepository stateRepository,
            GoogleDriveClient driveClient,
            TokenEncryptor encryptor,
            ClassroomDriveStateWriter stateWriter,
            @Value("${app.google-drive.client-id:}") String clientId,
            @Value("${app.google-drive.client-secret:}") String clientSecret,
            @Value("${app.google-drive.redirect-uri:http://localhost:3000/drive-callback.html}") String redirectUri,
            @Value("${app.google-drive.auth-url:https://accounts.google.com/o/oauth2/v2/auth}") String authUrl,
            @Value("${app.google-drive.scope:https://www.googleapis.com/auth/drive.file}") String scope) {
        this.classrooms = classrooms;
        this.connectionRepository = connectionRepository;
        this.stateRepository = stateRepository;
        this.driveClient = driveClient;
        this.encryptor = encryptor;
        this.stateWriter = stateWriter;
        this.clientId = clientId == null ? "" : clientId.trim();
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
        this.redirectUri = redirectUri == null ? "" : redirectUri.trim();
        this.authUrl = authUrl == null ? "https://accounts.google.com/o/oauth2/v2/auth" : authUrl.trim();
        this.scope = scope == null || scope.isBlank() ? "https://www.googleapis.com/auth/drive.file" : scope.trim();
    }

    @Transactional(readOnly = true)
    public DriveStorageStatusResponse getStatus(Long roomId) {
        if (classrooms.requireMember(roomId).getRole() == RoleName.STUDENT) {
            throw new ForbiddenOperationException("Drive settings are available to classroom staff only");
        }
        ClassroomDriveConnection conn = connectionRepository.findByClassroomId(roomId).orElse(null);
        return toStatusResponse(roomId, conn);
    }

    @Transactional
    public AuthorizeResponse startAuthorization(Long roomId, DriveOAuthMode requestedMode) {
        ClassroomMember cr = classrooms.requireCrMember(roomId);
        if (!isOAuthConfigured()) {
            throw new BadRequestException(
                    "Google Drive OAuth is not configured on the server. Set real GOOGLE_DRIVE_CLIENT_ID, "
                            + "GOOGLE_DRIVE_CLIENT_SECRET, GOOGLE_DRIVE_REDIRECT_URI, and DRIVE_TOKEN_ENCRYPTION_KEY.");
        }
        DriveOAuthMode mode = requestedMode == null ? DriveOAuthMode.CONNECT : requestedMode;
        String token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        Instant expiresAt = Instant.now().plus(Duration.ofMinutes(15));
        stateRepository.save(new DriveOAuthState(token, cr.getRoom(), cr.getUser(), mode, expiresAt));

        String url = authUrl
                + "?client_id=" + enc(clientId)
                + "&redirect_uri=" + enc(redirectUri)
                + "&response_type=code"
                + "&scope=" + enc(scope)
                + "&access_type=offline"
                + "&prompt=consent"
                + "&include_granted_scopes=true"
                + "&state=" + enc(token);
        return new AuthorizeResponse(url, token, mode, scope, expiresAt);
    }

    @Transactional
    public DriveStorageStatusResponse completeAuthorization(Long roomId, String code, String stateToken) {
        ClassroomMember cr = classrooms.requireCrMember(roomId);
        DriveOAuthState oauthState = stateRepository.findByStateToken(stateToken.trim())
                .orElseThrow(() -> new BadRequestException("Invalid Google Drive OAuth state"));
        if (!Objects.equals(oauthState.getClassroom().getId(), roomId)) {
            throw new BadRequestException("OAuth state does not belong to this classroom");
        }
        if (!Objects.equals(oauthState.getUser().getId(), cr.getUser().getId())) {
            throw new ForbiddenOperationException("Only the CR who initiated Google Drive authorization can complete it");
        }
        if (oauthState.isConsumed() || oauthState.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Google Drive OAuth state expired or was already used");
        }

        OAuthTokenResult tokens = driveClient.exchangeAuthorizationCode(code.trim(), redirectUri);
        ClassroomDriveConnection conn = connectionRepository.findByClassroomId(roomId).orElse(null);
        String encryptedRefresh;
        if (tokens.refreshToken() != null && !tokens.refreshToken().isBlank()) {
            encryptedRefresh = encryptor.encrypt(tokens.refreshToken());
        } else if (conn != null
                && oauthState.getMode() == DriveOAuthMode.RECONNECT
                && conn.getEncryptedRefreshToken() != null
                && !conn.getEncryptedRefreshToken().isBlank()) {
            encryptedRefresh = conn.getEncryptedRefreshToken();
        } else {
            throw new BadRequestException(
                    "Google OAuth did not issue a refresh token; please retry consent and approve offline access.");
        }
        String effectiveScope = tokens.scope() != null && !tokens.scope().isBlank() ? tokens.scope() : scope;

        if (conn == null) {
            conn = new ClassroomDriveConnection(
                    cr.getRoom(),
                    cr.getUser(),
                    tokens.accountEmail(),
                    encryptedRefresh,
                    effectiveScope,
                    DriveConnectionStatus.CONNECTED,
                    Instant.now());
        } else {
            // Preserve existing folderId/folderName on reconnect and CR handover so existing file links remain coherent.
            if (oauthState.getMode() == DriveOAuthMode.HANDOVER || oauthState.getMode() == DriveOAuthMode.CONNECT) {
                conn.setOwnerUser(cr.getUser());
            }
            conn.setConnectedAccountEmail(tokens.accountEmail());
            conn.setEncryptedRefreshToken(encryptedRefresh);
            conn.setGrantedScope(effectiveScope);
            conn.setStatus(DriveConnectionStatus.CONNECTED);
            conn.setLastError(null);
            conn.setConnectedAt(Instant.now());
        }

        oauthState.markConsumed();
        stateRepository.save(oauthState);
        ClassroomDriveConnection saved = connectionRepository.saveAndFlush(conn);
        return toStatusResponse(roomId, saved);
    }

    @Transactional(readOnly = true)
    public List<DriveFolder> listFolders(Long roomId) {
        classrooms.requireCrMember(roomId);
        ClassroomDriveConnection conn = requireConnectedForCr(roomId);
        String accessToken = refreshAccessToken(conn);
        try {
            return driveClient.listFolders(accessToken);
        } catch (DriveAuthorizationExpiredException ex) {
            stateWriter.markExpired(roomId, ex.getMessage());
            throw new ConflictException("Google Drive authorization expired; please reconnect Google Drive.");
        } catch (DriveTransientException ex) {
            stateWriter.recordError(roomId, ex.getMessage());
            throw new ServiceUnavailableException("Unable to list Google Drive folders right now; please retry.");
        }
    }

    @Transactional
    public DriveStorageStatusResponse createFolder(Long roomId, String name) {
        classrooms.requireCrMember(roomId);
        ClassroomDriveConnection conn = requireConnectedForCr(roomId);
        String accessToken = refreshAccessToken(conn);
        DriveFolder folder;
        try {
            folder = driveClient.createFolder(accessToken, name.trim());
        } catch (DriveAuthorizationExpiredException ex) {
            stateWriter.markExpired(roomId, ex.getMessage());
            throw new ConflictException("Google Drive authorization expired; please reconnect Google Drive.");
        } catch (DriveTransientException ex) {
            stateWriter.recordError(roomId, ex.getMessage());
            throw new ServiceUnavailableException("Unable to create Google Drive folder right now; please retry.");
        }
        conn.setFolder(folder.id(), folder.name());
        conn.setLastError(null);
        return toStatusResponse(roomId, connectionRepository.saveAndFlush(conn));
    }

    @Transactional
    public DriveStorageStatusResponse selectFolder(Long roomId, String folderId) {
        classrooms.requireCrMember(roomId);
        ClassroomDriveConnection conn = requireConnectedForCr(roomId);
        String accessToken = refreshAccessToken(conn);
        DriveFolder folder;
        try {
            folder = driveClient.getFolder(accessToken, folderId.trim());
        } catch (DriveAuthorizationExpiredException ex) {
            stateWriter.markExpired(roomId, ex.getMessage());
            throw new ConflictException("Google Drive authorization expired; please reconnect Google Drive.");
        } catch (DriveTransientException ex) {
            stateWriter.recordError(roomId, ex.getMessage());
            throw new ServiceUnavailableException("Unable to inspect Google Drive folder right now; please retry.");
        }
        conn.setFolder(folder.id(), folder.name());
        conn.setLastError(null);
        return toStatusResponse(roomId, connectionRepository.saveAndFlush(conn));
    }

    @Transactional
    public DriveStorageStatusResponse disconnect(Long roomId) {
        classrooms.requireCrMember(roomId);
        ClassroomDriveConnection conn = connectionRepository.findByClassroomId(roomId)
                .orElseThrow(() -> new BadRequestException("Google Drive is not connected for this classroom"));
        conn.setStatus(DriveConnectionStatus.DISCONNECTED);
        conn.setEncryptedRefreshToken(null);
        conn.setLastError(null);
        return toStatusResponse(roomId, connectionRepository.saveAndFlush(conn));
    }

    public DriveConnectionStatus effectiveStatus(Long roomId, ClassroomDriveConnection conn) {
        if (conn == null) {
            return DriveConnectionStatus.DISCONNECTED;
        }
        if (conn.getStatus() == DriveConnectionStatus.CONNECTED && !isOwnerActiveCr(roomId, conn)) {
            return DriveConnectionStatus.HANDOVER_REQUIRED;
        }
        return conn.getStatus();
    }

    private boolean isOwnerActiveCr(Long roomId, ClassroomDriveConnection conn) {
        if (conn.getOwnerUser() == null) {
            return false;
        }
        return classrooms.findApprovedMember(roomId, conn.getOwnerUser().getId())
                .map(m -> m.getRole() == RoleName.CR)
                .orElse(false);
    }

    private ClassroomDriveConnection requireConnectedForCr(Long roomId) {
        ClassroomDriveConnection conn = connectionRepository.findByClassroomId(roomId)
                .orElseThrow(() -> new BadRequestException("Connect Google Drive for this classroom first"));
        DriveConnectionStatus effective = effectiveStatus(roomId, conn);
        if (effective != DriveConnectionStatus.CONNECTED) {
            throw new ConflictException("Google Drive connection status is " + effective
                    + "; reconnect or complete CR handover first.");
        }
        return conn;
    }

    private String refreshAccessToken(ClassroomDriveConnection conn) {
        if (conn.getEncryptedRefreshToken() == null || conn.getEncryptedRefreshToken().isBlank()) {
            stateWriter.markExpired(conn.getClassroom().getId(), "Missing refresh credential");
            throw new ConflictException("Google Drive credential missing; please reconnect.");
        }
        try {
            return driveClient.refreshAccessToken(encryptor.decrypt(conn.getEncryptedRefreshToken()));
        } catch (DriveAuthorizationExpiredException ex) {
            stateWriter.markExpired(conn.getClassroom().getId(), ex.getMessage());
            throw new ConflictException("Google Drive authorization expired; please reconnect Google Drive.");
        } catch (DriveTransientException ex) {
            stateWriter.recordError(conn.getClassroom().getId(), ex.getMessage());
            throw new ServiceUnavailableException("Google Drive token refresh temporarily failed; please retry.");
        }
    }

    private boolean isOAuthConfigured() {
        return !clientId.isBlank()
                && !clientSecret.isBlank()
                && !clientId.toLowerCase().startsWith("replace-with-")
                && !clientSecret.toLowerCase().startsWith("replace-with-");
    }

    private DriveStorageStatusResponse toStatusResponse(Long roomId, ClassroomDriveConnection conn) {
        boolean configured = isOAuthConfigured();
        if (conn == null) {
            return new DriveStorageStatusResponse(
                    roomId,
                    configured,
                    redirectUri,
                    DriveConnectionStatus.DISCONNECTED,
                    null,
                    null,
                    null,
                    null,
                    null,
                    scope,
                    null,
                    null,
                    SHARING_BOUNDARY_NOTICE);
        }
        return new DriveStorageStatusResponse(
                roomId,
                configured,
                redirectUri,
                effectiveStatus(roomId, conn),
                conn.getOwnerUser() == null ? null : conn.getOwnerUser().getId(),
                conn.getOwnerUser() == null ? null : conn.getOwnerUser().getName(),
                conn.getConnectedAccountEmail(),
                conn.getFolderId(),
                conn.getFolderName(),
                conn.getGrantedScope(),
                conn.getLastError(),
                conn.getConnectedAt(),
                SHARING_BOUNDARY_NOTICE);
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
