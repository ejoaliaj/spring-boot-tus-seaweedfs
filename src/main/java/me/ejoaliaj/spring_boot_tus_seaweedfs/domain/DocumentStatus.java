package me.ejoaliaj.spring_boot_tus_seaweedfs.domain;

/**
 * Lifecycle of a {@link Document}. The record is created {@link #PENDING} before the
 * file is uploaded, then moved to {@link #READY} by the tusd {@code post-finish} hook
 * once the bytes are fully stored in SeaweedFS.
 */
public enum DocumentStatus {
    /** Record created; file not yet (fully) uploaded. */
    PENDING,
    /** File fully stored in SeaweedFS; {@code s3Key} is populated. */
    READY,
    /** Upload was terminated/cancelled by the client. */
    CANCELLED
}
