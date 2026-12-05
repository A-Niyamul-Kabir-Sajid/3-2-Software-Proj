package edu.kuet.classsync.upload.storage;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Concrete Abstract Factory producing local disk storage and backend download URLs. */
@Component
@ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalStorageFactory implements StorageFactory {

    private final FileStorage storage;
    private final UrlResolver urlResolver;

    public LocalStorageFactory(@Value("${app.upload.dir:./uploads}") String uploadDir) {
        this.storage = new LocalFileStorage(Path.of(uploadDir));
        this.urlResolver = id -> "/api/v1/files/" + id;
    }

    @Override
    public FileStorage createStorage() {
        return storage;
    }

    @Override
    public UrlResolver createUrlResolver() {
        return urlResolver;
    }
}
