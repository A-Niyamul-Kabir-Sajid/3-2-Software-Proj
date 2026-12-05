package edu.kuet.classsync.upload.storage;

import edu.kuet.classsync.upload.entity.StorageType;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/** Product interface in the {@link StorageFactory} Abstract Factory for persisting file bytes. */
public interface FileStorage {

    String store(MultipartFile file, String storedName);

    Resource loadAsResource(String storedName);

    void delete(String storedName);

    StorageType storageType();
}
