package edu.kuet.classsync.upload.drive;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Persists Drive connection error/expiry transitions in an independent transaction so rollbacks never erase them. */
@Service
public class ClassroomDriveStateWriter {

    private final ClassroomDriveConnectionRepository repository;

    public ClassroomDriveStateWriter(ClassroomDriveConnectionRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markExpired(Long classroomId, String errorMessage) {
        repository.findByClassroomId(classroomId).ifPresent(conn -> {
            conn.setStatus(DriveConnectionStatus.EXPIRED);
            conn.setLastError(truncate(errorMessage));
            repository.saveAndFlush(conn);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordError(Long classroomId, String errorMessage) {
        repository.findByClassroomId(classroomId).ifPresent(conn -> {
            conn.setLastError(truncate(errorMessage));
            repository.saveAndFlush(conn);
        });
    }

    private static String truncate(String msg) {
        if (msg == null) {
            return null;
        }
        return msg.length() <= 500 ? msg : msg.substring(0, 500);
    }
}
