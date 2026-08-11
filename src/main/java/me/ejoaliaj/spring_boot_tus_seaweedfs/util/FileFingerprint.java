package me.ejoaliaj.spring_boot_tus_seaweedfs.util;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Content-based fingerprint for uploaded files: a deterministic hash of the bytes,
 * so the <em>same file uploaded twice yields the same fingerprint</em>. Unlike a random
 * {@code UUID}, this is a function of content only — use it for deduplication (has this
 * exact file been stored before?) or as a stable tus resume key.
 *
 * <p>SHA-256 is streamed a buffer at a time, so arbitrarily large files are hashed
 * without loading them into memory.
 */
public final class FileFingerprint {

    private static final String ALGORITHM = "SHA-256";
    private static final int BUFFER_SIZE = 8192;

    private FileFingerprint() {
    }

    /**
     * Computes the SHA-256 fingerprint of a file's contents as a lowercase hex string.
     * Two files with identical bytes always return the same value; any single-byte
     * difference produces a completely different fingerprint.
     *
     * @param file an existing, readable file
     * @return the 64-character hex-encoded SHA-256 digest
     * @throws IOException if the file cannot be read
     */
    public static String of(File file) throws IOException {
        MessageDigest digest = newDigest();
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file.toPath()));
             DigestInputStream digestStream = new DigestInputStream(in, digest)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            while (digestStream.read(buffer) != -1) {
                // reading is enough — DigestInputStream feeds the bytes into the digest.
            }
        }
        return toHex(digest.digest());
    }

    /**
     * A fresh SHA-256 digest, for callers that hash a stream as it passes through rather
     * than re-reading a file (see {@code StagedUpload}). Pair with {@link #toHex(byte[])}
     * so every fingerprint in the app is produced the same way.
     */
    public static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance(ALGORITHM);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed present on every JVM; this cannot happen in practice.
            throw new IllegalStateException(ALGORITHM + " not available", e);
        }
    }

    /** Hex-encodes a digest into the same lowercase form {@link #of(File)} returns. */
    public static String toHex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            hex.append(Character.forDigit((b >> 4) & 0xF, 16));
            hex.append(Character.forDigit(b & 0xF, 16));
        }
        return hex.toString();
    }
}