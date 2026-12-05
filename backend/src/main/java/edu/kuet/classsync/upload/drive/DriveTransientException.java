package edu.kuet.classsync.upload.drive;

/** Thrown on transient Google Drive HTTP/I/O failures eligible for bounded retries. */
public class DriveTransientException extends RuntimeException {

    public DriveTransientException(String message) {
        super(message);
    }

    public DriveTransientException(String message, Throwable cause) {
        super(message, cause);
    }
}
