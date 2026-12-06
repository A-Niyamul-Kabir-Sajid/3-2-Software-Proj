package edu.kuet.classsync.upload.drive;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.common.exception.BadRequestException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Production HTTP adapter calling Google OAuth2 and Google Drive API v3 over {@link RestClient}. */
@Component
public class HttpGoogleDriveClient implements GoogleDriveClient {

    private static final String FOLDER_MIME = "application/vnd.google-apps.folder";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String clientId;
    private final String clientSecret;
    private final String tokenUrl;
    private final String apiBaseUrl;

    public HttpGoogleDriveClient(
            ObjectMapper objectMapper,
            @Value("${app.google-drive.client-id:}") String clientId,
            @Value("${app.google-drive.client-secret:}") String clientSecret,
            @Value("${app.google-drive.token-url:https://oauth2.googleapis.com/token}") String tokenUrl,
            @Value("${app.google-drive.api-base-url:https://www.googleapis.com}") String apiBaseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
        this.objectMapper = objectMapper;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.tokenUrl = tokenUrl;
        this.apiBaseUrl = apiBaseUrl;
    }

    @Override
    public OAuthTokenResult exchangeAuthorizationCode(String code, String redirectUri) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");

        try {
            JsonNode body = restClient.post()
                    .uri(tokenUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
            if (body == null || !body.hasNonNull("access_token")) {
                throw new DriveTransientException("Google token endpoint returned an empty response");
            }
            String accessToken = body.get("access_token").asText();
            String refreshToken = body.hasNonNull("refresh_token") ? body.get("refresh_token").asText() : null;
            String scope = body.hasNonNull("scope") ? body.get("scope").asText() : "";
            String email = fetchUserEmail(accessToken);
            return new OAuthTokenResult(refreshToken, accessToken, email, scope);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 400 || ex.getStatusCode().value() == 401) {
                String detail = extractOAuthError(ex.getResponseBodyAsString());
                throw new BadRequestException(detail.isBlank()
                        ? "Google OAuth authorization code was rejected or expired"
                        : "Google OAuth failed: " + detail);
            }
            throw new DriveTransientException("Google OAuth token exchange failed: " + ex.getStatusCode(), ex);
        } catch (RestClientException ex) {
            throw new DriveTransientException("Google OAuth token exchange failed", ex);
        }
    }

    private String extractOAuthError(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return "";
        }
        try {
            JsonNode node = objectMapper.readTree(rawBody);
            String err = node.path("error").asText("");
            String desc = node.path("error_description").asText("");
            if (!err.isBlank() && !desc.isBlank()) {
                return err + " (" + desc + ")";
            }
            return !desc.isBlank() ? desc : err;
        } catch (Exception ignored) {
            return "";
        }
    }

    @Override
    public String refreshAccessToken(String refreshToken) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("refresh_token", refreshToken);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("grant_type", "refresh_token");

        try {
            JsonNode body = restClient.post()
                    .uri(tokenUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
            if (body == null || !body.hasNonNull("access_token")) {
                throw new DriveTransientException("Google token refresh returned an empty response");
            }
            return body.get("access_token").asText();
        } catch (RestClientResponseException ex) {
            String text = ex.getResponseBodyAsString();
            if (ex.getStatusCode().value() == 400 || ex.getStatusCode().value() == 401
                    || (text != null && text.contains("invalid_grant"))) {
                throw new DriveAuthorizationExpiredException("Google Drive refresh token expired or revoked", ex);
            }
            throw new DriveTransientException("Google Drive token refresh failed: " + ex.getStatusCode(), ex);
        } catch (RestClientException ex) {
            throw new DriveTransientException("Google Drive token refresh failed", ex);
        }
    }

    @Override
    public DriveFolder createFolder(String accessToken, String folderName) {
        try {
            JsonNode res = restClient.post()
                    .uri(apiBaseUrl + "/drive/v3/files?fields=id,name")
                    .header("Authorization", "Bearer " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("name", folderName, "mimeType", FOLDER_MIME))
                    .retrieve()
                    .body(JsonNode.class);
            if (res == null || !res.hasNonNull("id")) {
                throw new DriveTransientException("Google Drive did not return folder ID");
            }
            return new DriveFolder(res.get("id").asText(), res.path("name").asText(folderName));
        } catch (RestClientResponseException ex) {
            throw mapResponseException("create folder", ex);
        } catch (RestClientException ex) {
            throw new DriveTransientException("Failed to create Google Drive folder", ex);
        }
    }

    @Override
    public List<DriveFolder> listFolders(String accessToken) {
        String query = "mimeType='" + FOLDER_MIME + "' and trashed=false";
        try {
            JsonNode res = restClient.get()
                    .uri(apiBaseUrl + "/drive/v3/files?q={q}&fields=files(id,name)&orderBy=name", query)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(JsonNode.class);
            List<DriveFolder> folders = new ArrayList<>();
            if (res != null && res.has("files")) {
                for (JsonNode item : res.get("files")) {
                    folders.add(new DriveFolder(item.get("id").asText(), item.path("name").asText("Untitled")));
                }
            }
            return List.copyOf(folders);
        } catch (RestClientResponseException ex) {
            throw mapResponseException("list folders", ex);
        } catch (RestClientException ex) {
            throw new DriveTransientException("Failed to list Google Drive folders", ex);
        }
    }

    @Override
    public DriveFolder getFolder(String accessToken, String folderId) {
        try {
            JsonNode res = restClient.get()
                    .uri(apiBaseUrl + "/drive/v3/files/{id}?fields=id,name,mimeType,trashed", folderId)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(JsonNode.class);
            if (res == null || !res.hasNonNull("id") || res.path("trashed").asBoolean(false)
                    || !FOLDER_MIME.equals(res.path("mimeType").asText())) {
                throw new BadRequestException("Selected Google Drive item is not an active folder");
            }
            return new DriveFolder(res.get("id").asText(), res.path("name").asText("Folder"));
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new BadRequestException("Selected Google Drive folder was not found or not accessible");
            }
            throw mapResponseException("get folder", ex);
        } catch (RestClientException ex) {
            throw new DriveTransientException("Failed to inspect Google Drive folder", ex);
        }
    }

    @Override
    public DriveUploadedFile uploadFile(
            String accessToken, String folderId, String fileName, String contentType, byte[] content) {
        String boundary = "classsync-" + UUID.randomUUID();
        try {
            String metadataJson = objectMapper.writeValueAsString(
                    Map.of("name", fileName, "parents", List.of(folderId)));
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write(("--" + boundary + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            body.write(metadataJson.getBytes(StandardCharsets.UTF_8));
            body.write(("\r\n--" + boundary + "\r\nContent-Type: " + contentType + "\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            body.write(content);
            body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

            JsonNode res = restClient.post()
                    .uri(apiBaseUrl + "/upload/drive/v3/files?uploadType=multipart&fields=id,name,size,parents")
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "multipart/related; boundary=" + boundary)
                    .body(body.toByteArray())
                    .retrieve()
                    .body(JsonNode.class);
            if (res == null || !res.hasNonNull("id")) {
                throw new DriveTransientException("Google Drive upload returned no file ID");
            }
            long size = res.hasNonNull("size") ? res.get("size").asLong() : content.length;
            return new DriveUploadedFile(res.get("id").asText(), folderId, res.path("name").asText(fileName), size);
        } catch (IOException ex) {
            throw new DriveTransientException("Failed to encode multipart Drive upload", ex);
        } catch (RestClientResponseException ex) {
            throw mapResponseException("upload file", ex);
        } catch (RestClientException ex) {
            throw new DriveTransientException("Google Drive upload failed", ex);
        }
    }

    @Override
    public byte[] downloadFile(String accessToken, String providerFileId) {
        try {
            byte[] bytes = restClient.get()
                    .uri(apiBaseUrl + "/drive/v3/files/{id}?alt=media", providerFileId)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(byte[].class);
            if (bytes == null) {
                throw new DriveTransientException("Google Drive returned empty file content");
            }
            return bytes;
        } catch (RestClientResponseException ex) {
            throw mapResponseException("download file", ex);
        } catch (RestClientException ex) {
            throw new DriveTransientException("Google Drive download failed", ex);
        }
    }

    @Override
    public void deleteFile(String accessToken, String providerFileId) {
        try {
            restClient.delete()
                    .uri(apiBaseUrl + "/drive/v3/files/{id}", providerFileId)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return;
            }
            throw mapResponseException("delete file", ex);
        } catch (RestClientException ex) {
            throw new DriveTransientException("Google Drive delete failed", ex);
        }
    }

    private String fetchUserEmail(String accessToken) {
        try {
            JsonNode about = restClient.get()
                    .uri(apiBaseUrl + "/drive/v3/about?fields=user(emailAddress)")
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(JsonNode.class);
            if (about != null && about.has("user") && about.get("user").hasNonNull("emailAddress")) {
                return about.get("user").get("emailAddress").asText();
            }
        } catch (RestClientException ignored) {
            // Optional diagnostic field; drive.file scope may omit email.
        }
        return null;
    }

    private static RuntimeException mapResponseException(String action, RestClientResponseException ex) {
        int code = ex.getStatusCode().value();
        if (code == 401 || code == 403) {
            return new DriveAuthorizationExpiredException("Google Drive authorization rejected on " + action, ex);
        }
        return new DriveTransientException("Google Drive error on " + action + ": HTTP " + code, ex);
    }
}
