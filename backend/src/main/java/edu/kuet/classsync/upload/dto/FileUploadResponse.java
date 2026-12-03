package edu.kuet.classsync.upload.dto;

/** Public response returned after uploading a file. */
public record FileUploadResponse(Long id, String name, String url, long size) { }
