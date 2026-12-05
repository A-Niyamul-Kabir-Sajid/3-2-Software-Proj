package edu.kuet.classsync.upload.drive;

/** Lifecycle state of a classroom's Google Drive storage connection. */
public enum DriveConnectionStatus {
    CONNECTED,
    EXPIRED,
    DISCONNECTED,
    HANDOVER_REQUIRED
}
