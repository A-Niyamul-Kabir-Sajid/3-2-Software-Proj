package edu.kuet.classsync.upload.dto;

import edu.kuet.classsync.upload.entity.Attachment;
import org.springframework.core.io.Resource;

/** Internal bundle holding attachment metadata alongside its readable resource. */
public record FileDownload(Attachment attachment, Resource resource) { }
