package me.ejoaliaj.spring_boot_tus_seaweedfs.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Business record that a file upload is attached to. Created (PENDING) via
 * {@code POST /documents} before the upload starts; the {@code documentId} is then
 * passed as tus metadata so the {@code post-finish} hook can link the stored file
 * back to this row.
 *
 * <p>This is where your upload-related business data lives — extend it with whatever
 * fields your domain needs ({@code title} is just an example).
 */
@Entity
@Table(name = "documents")
public class Document {

    /** Application-generated UUID; travels to tusd as the {@code documentId} metadata. */
    @Id
    @Column(length = 36)
    private String id;

    /** Example business field. */
    private String title;

    private String filename;

    private String contentType;

    /**
     * SHA-256 of the file's bytes ({@link me.ejoaliaj.spring_boot_tus_seaweedfs.util.FileFingerprint}).
     * Deterministic per content, so it doubles as a dedup key and as the tus resume key.
     * Set whenever the bytes pass through this server; null when a client uploads straight
     * to tusd, since then the server never sees them.
     */
    @Column(length = 64)
    private String contentHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DocumentStatus status;

    /** tusd's own upload id (distinct from {@link #id}); set on completion. */
    private String tusUploadId;

    /** Object key in the SeaweedFS bucket; set on completion. */
    private String s3Key;

    private Long size;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant completedAt;

    protected Document() {
        // for JPA
    }

    public Document(String id, String title, String filename, String contentType) {
        this(id, title, filename, contentType, null);
    }

    public Document(String id, String title, String filename, String contentType, String contentHash) {
        this.id = id;
        this.title = title;
        this.filename = filename;
        this.contentType = contentType;
        this.contentHash = contentHash;
        this.status = DocumentStatus.PENDING;
        this.createdAt = Instant.now();
    }

    public void markReady(String tusUploadId, String s3Key, Long size) {
        this.tusUploadId = tusUploadId;
        this.s3Key = s3Key;
        this.size = size;
        this.status = DocumentStatus.READY;
        this.completedAt = Instant.now();
    }

    public void markCancelled() {
        this.status = DocumentStatus.CANCELLED;
        this.completedAt = Instant.now();
    }

    public boolean isPending() {
        return status == DocumentStatus.PENDING;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getFilename() {
        return filename;
    }

    public String getContentType() {
        return contentType;
    }

    public String getContentHash() {
        return contentHash;
    }

    public DocumentStatus getStatus() {
        return status;
    }

    public String getTusUploadId() {
        return tusUploadId;
    }

    public String getS3Key() {
        return s3Key;
    }

    public Long getSize() {
        return size;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
