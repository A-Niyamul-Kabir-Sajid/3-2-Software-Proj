package edu.kuet.classsync.upload.storage;

import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.upload.entity.StorageType;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.multipart.MultipartFile;

/** Stores and serves uploaded files from the local filesystem directory. */
public class LocalFileStorage implements FileStorage {

    private final Path rootDir;

    public LocalFileStorage(Path rootDir) {
        this.rootDir = rootDir.toAbsolutePath().normalize();
    }

    @Override
    public String store(MultipartFile file, String storedName) {
        try {
            Files.createDirectories(rootDir);
            Path target = resolveSafe(storedName);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return storedName;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded file", ex);
        }
    }

    @Override
    public Resource loadAsResource(String storedName) {
        Path file = resolveSafe(storedName);
        try {
            Resource resource = new UrlResource(file.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new ResourceNotFoundException("File", storedName);
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("File", storedName);
        }
    }

    @Override
    public void delete(String storedName) {
        try {
            Files.deleteIfExists(resolveSafe(storedName));
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to delete stored file " + storedName, ex);
        }
    }

    @Override
    public StorageType storageType() {
        return StorageType.LOCAL;
    }

    private Path resolveSafe(String storedName) {
        Path resolved = rootDir.resolve(storedName).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new BadRequestException("Invalid stored file path");
        }
        return resolved;
    }
}
