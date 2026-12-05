package edu.kuet.classsync.upload.drive;

import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.AuthorizeRequest;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.AuthorizeResponse;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.CallbackRequest;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.CreateFolderRequest;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.DriveStorageStatusResponse;
import edu.kuet.classsync.upload.drive.ClassroomDriveDtos.SelectFolderRequest;
import edu.kuet.classsync.upload.drive.GoogleDriveClient.DriveFolder;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Classroom Settings -> Storage -> Google Drive configuration endpoints. */
@RestController
@RequestMapping("/api/v1/classrooms/{roomId}/storage/google-drive")
public class ClassroomDriveController {

    private final ClassroomDriveService driveService;

    public ClassroomDriveController(ClassroomDriveService driveService) {
        this.driveService = driveService;
    }

    @GetMapping
    public DriveStorageStatusResponse status(@PathVariable Long roomId) {
        return driveService.getStatus(roomId);
    }

    @PostMapping("/authorize")
    public AuthorizeResponse authorize(
            @PathVariable Long roomId,
            @RequestBody(required = false) AuthorizeRequest request) {
        DriveOAuthMode mode = request == null ? DriveOAuthMode.CONNECT : request.mode();
        return driveService.startAuthorization(roomId, mode);
    }

    @PostMapping("/callback")
    public DriveStorageStatusResponse callback(
            @PathVariable Long roomId,
            @Valid @RequestBody CallbackRequest request) {
        return driveService.completeAuthorization(roomId, request.code(), request.state());
    }

    @GetMapping("/folders")
    public List<DriveFolder> listFolders(@PathVariable Long roomId) {
        return driveService.listFolders(roomId);
    }

    @PostMapping("/folders")
    public DriveStorageStatusResponse createFolder(
            @PathVariable Long roomId,
            @Valid @RequestBody CreateFolderRequest request) {
        return driveService.createFolder(roomId, request.name());
    }

    @PutMapping("/folder")
    public DriveStorageStatusResponse selectFolder(
            @PathVariable Long roomId,
            @Valid @RequestBody SelectFolderRequest request) {
        return driveService.selectFolder(roomId, request.folderId());
    }

    @PostMapping("/disconnect")
    public DriveStorageStatusResponse disconnect(@PathVariable Long roomId) {
        return driveService.disconnect(roomId);
    }
}
