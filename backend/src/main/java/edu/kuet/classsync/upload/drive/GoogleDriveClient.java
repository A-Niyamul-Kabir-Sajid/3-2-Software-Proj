package edu.kuet.classsync.upload.drive;

import java.util.List;

/** Adapter interface hiding Google OAuth2 and Google Drive REST v3 calls behind clean domain operations. */
public interface GoogleDriveClient {

    record OAuthTokenResult(String refreshToken, String accessToken, String accountEmail, String scope) { }

    record DriveFolder(String id, String name) { }

    record DriveUploadedFile(String fileId, String folderId, String name, long sizeBytes) { }

    OAuthTokenResult exchangeAuthorizationCode(String code, String redirectUri);

    String refreshAccessToken(String refreshToken);

    DriveFolder createFolder(String accessToken, String folderName);

    List<DriveFolder> listFolders(String accessToken);

    DriveFolder getFolder(String accessToken, String folderId);

    DriveUploadedFile uploadFile(String accessToken, String folderId, String fileName, String contentType, byte[] content);

    byte[] downloadFile(String accessToken, String providerFileId);

    void deleteFile(String accessToken, String providerFileId);
}
