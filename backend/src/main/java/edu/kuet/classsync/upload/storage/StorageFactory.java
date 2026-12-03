package edu.kuet.classsync.upload.storage;

/** Abstract Factory creating matching {@link FileStorage} and {@link UrlResolver} implementations. */
public interface StorageFactory {

    FileStorage createStorage();

    UrlResolver createUrlResolver();
}
