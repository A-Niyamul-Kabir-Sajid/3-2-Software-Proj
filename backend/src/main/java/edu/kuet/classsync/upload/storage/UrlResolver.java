package edu.kuet.classsync.upload.storage;

/** Product interface in the {@link StorageFactory} Abstract Factory for resolving download URLs. */
public interface UrlResolver {

    String resolve(Long attachmentId);
}
