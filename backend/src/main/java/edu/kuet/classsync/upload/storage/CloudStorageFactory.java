package edu.kuet.classsync.upload.storage;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Placeholder Abstract Factory for future S3/object-storage integration when
 * {@code app.storage.type=cloud} is configured.
 */
@Component
@ConditionalOnProperty(name = "app.storage.type", havingValue = "cloud")
public class CloudStorageFactory implements StorageFactory {

    @Override
    public FileStorage createStorage() {
        throw new UnsupportedOperationException("Cloud storage is not implemented yet");
    }

    @Override
    public UrlResolver createUrlResolver() {
        throw new UnsupportedOperationException("Cloud storage URL resolver is not implemented yet");
    }
}
