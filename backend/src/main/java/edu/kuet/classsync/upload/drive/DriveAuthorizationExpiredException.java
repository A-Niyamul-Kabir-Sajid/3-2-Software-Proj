package edu.kuet.classsync.upload.drive;

/** Thrown when Google Drive rejects a refresh or access token because consent expired or was revoked. */
public class DriveAuthorizationExpiredException extends RuntimeException {

    public DriveAuthorizationExpiredException(String message) {
        super(message);
    }

    public DriveAuthorizationExpiredException(String message, Throwable cause) {
        super(message, cause);
    }
}
