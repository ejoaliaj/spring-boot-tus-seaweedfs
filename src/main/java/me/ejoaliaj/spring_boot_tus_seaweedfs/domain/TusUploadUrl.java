package me.ejoaliaj.spring_boot_tus_seaweedfs.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The URL tusd assigned to an in-progress upload, keyed by the fingerprint of its content.
 *
 * <p>This row is the entire basis of resuming. When an upload fails partway, tusd still
 * holds the bytes it received; finding them again means knowing the URL it handed out. The
 * fingerprint is the SHA-256 of the file, so re-uploading the same file produces the same
 * key and finds the same URL — the push continues from tusd's offset instead of restarting.
 *
 * <p>Rows are removed by the tus client once an upload completes, so this table holds only
 * uploads still in flight. {@link #createdAt} is there so abandoned rows can be swept.
 */
@Entity
@Table(name = "tus_upload_urls")
public class TusUploadUrl {

    /** SHA-256 of the file's contents; the tus resume key. */
    @Id
    @Column(length = 64)
    private String fingerprint;

    /** The upload URL tusd returned at creation. */
    @Column(nullable = false, length = 512)
    private String url;

    @Column(nullable = false)
    private Instant createdAt;

    protected TusUploadUrl() {
        // for JPA
    }

    public TusUploadUrl(String fingerprint, String url) {
        this.fingerprint = fingerprint;
        this.url = url;
        this.createdAt = Instant.now();
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public String getUrl() {
        return url;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
