package me.ejoaliaj.spring_boot_tus_seaweedfs.service;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import me.ejoaliaj.spring_boot_tus_seaweedfs.util.FileFingerprint;

/**
 * A request's bytes spooled to a local file, fingerprinted on the way in.
 *
 * <p>The staging step is not incidental — it is what makes the push to tusd resumable.
 * tus resumes by seeking to an offset and re-reading from there, and a servlet request
 * stream can do neither: it is one-shot, and its bytes are gone once the handler returns.
 * A file on disk is re-readable, so an attempt that dies halfway can pick up where it
 * stopped. The same property lets the fingerprint be computed before the upload starts.
 *
 * <p>Staging is request-scoped, so an OS temp file is the right home: on a retry the
 * browser re-sends the bytes and we stage them again. What must outlive the request is
 * the fingerprint-to-upload-URL mapping, which is why {@code DatabaseTusURLStore} keeps
 * that in the database rather than in memory.
 *
 * <p>Always use with try-with-resources; {@link #close()} removes the file.
 */
public final class StagedUpload implements Closeable {

    private static final Logger log = LoggerFactory.getLogger(StagedUpload.class);

    private final Path path;
    private final String contentHash;

    private StagedUpload(Path path, String contentHash) {
        this.path = path;
        this.contentHash = contentHash;
    }

    /**
     * Spools {@code in} to a temp file, hashing it in the same pass.
     *
     * @return the staged file and the SHA-256 of its contents
     * @throws IOException if the bytes cannot be read or written; no file is left behind
     */
    public static StagedUpload stage(InputStream in) throws IOException {
        Path path = Files.createTempFile("server-upload-", ".tmp");
        MessageDigest digest = FileFingerprint.newDigest();
        try (DigestInputStream digestStream = new DigestInputStream(in, digest)) {
            Files.copy(digestStream, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.deleteIfExists(path);
            throw e;
        }
        return new StagedUpload(path, FileFingerprint.toHex(digest.digest()));
    }

    /** The staged file. Readable until {@link #close()}. */
    public Path path() {
        return path;
    }

    /** SHA-256 of the staged bytes: the tus resume key and the Document's content hash. */
    public String contentHash() {
        return contentHash;
    }

    /**
     * Deletes the staged file. Failures are logged rather than thrown, so that a delete
     * problem can never mask the exception that caused the upload to fail in the first place.
     */
    @Override
    public void close() {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("Could not delete staged upload {}", path, e);
        }
    }
}
