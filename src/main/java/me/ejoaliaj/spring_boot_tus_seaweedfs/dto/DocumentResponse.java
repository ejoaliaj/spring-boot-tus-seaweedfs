package me.ejoaliaj.spring_boot_tus_seaweedfs.dto;

import java.time.Instant;

import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.Document;
import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.DocumentStatus;

/**
 * View of a {@link Document} returned to clients. {@code id} is what the uploader
 * must pass to tus as the {@code documentId} metadata.
 */
public record DocumentResponse(
        String id,
        String title,
        String filename,
        String contentType,
        String contentHash,
        DocumentStatus status,
        String s3Key,
        Long size,
        Instant createdAt,
        Instant completedAt) {

    public static DocumentResponse from(Document document) {
        return new DocumentResponse(
                document.getId(),
                document.getTitle(),
                document.getFilename(),
                document.getContentType(),
                document.getContentHash(),
                document.getStatus(),
                document.getS3Key(),
                document.getSize(),
                document.getCreatedAt(),
                document.getCompletedAt());
    }
}
