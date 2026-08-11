package me.ejoaliaj.spring_boot_tus_seaweedfs.service;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.tus.java.client.ProtocolException;
import io.tus.java.client.TusClient;
import io.tus.java.client.TusExecutor;
import io.tus.java.client.TusURLStore;
import io.tus.java.client.TusUpload;
import io.tus.java.client.TusUploader;
import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.Document;
import me.ejoaliaj.spring_boot_tus_seaweedfs.util.FileFingerprint;

/**
 * Pushes a file the server already holds into tusd. Both upload paths land here: bytes a
 * browser posted to {@code /uploads} (staged to disk first, see {@link StagedUpload}) and
 * files that originate on the backend (batch jobs, migrations).
 *
 * <p>Going through tusd means the same {@code pre-create}/{@code post-finish} hooks fire, so
 * the {@link Document} is created PENDING here and flipped to READY by the hook — the same
 * lifecycle a direct-to-tusd upload would produce.
 *
 * <p>Resuming is keyed on the SHA-256 of the content, so re-uploading the same file finds the
 * upload tusd already started and continues from its offset rather than re-sending bytes
 * tusd already has. The mapping lives in {@link DatabaseTusURLStore}, so it survives restarts.
 * Note this only covers the leg from here to tusd; bytes lost between a browser and this
 * server are gone, and the browser must re-send them.
 */
@Service
public class UploadService {

    private static final Logger log = LoggerFactory.getLogger(UploadService.class);

    private static final int CHUNK_SIZE = 1024 * 1024;

    private final DocumentService documentService;
    private final TusURLStore urlStore;

    /** tusd upload-creation endpoint */
    @Value("${tus.server-url}")
    private String tusServerUrl;

    public UploadService(DocumentService documentService, TusURLStore urlStore) {
        this.documentService = documentService;
        this.urlStore = urlStore;
    }

    /**
     * Uploads a file already on the server's disk, hashing it here.
     *
     * <p>For the browser path prefer {@link #upload(Path, String, String, String, String)},
     * which reuses the fingerprint computed while staging instead of re-reading the file.
     *
     * @return the id of the {@link Document}; the {@code post-finish} hook marks it READY.
     */
    public String uploadFile(File file, String title, String filename, String contentType)
            throws IOException, ProtocolException {
        return upload(file.toPath(), FileFingerprint.of(file), title, filename, contentType);
    }

    /**
     * Uploads a file whose fingerprint is already known.
     *
     * @param file        a readable file; it must stay readable for the whole call
     * @param contentHash SHA-256 of {@code file}'s bytes, used as the tus resume key
     * @return the id of the {@link Document}; the {@code post-finish} hook marks it READY.
     */
    public String upload(Path file, String contentHash, String title, String filename, String contentType)
            throws IOException, ProtocolException {

        // Reuse the record from an earlier unfinished attempt at these bytes, so the
        // documentId in tusd's metadata still matches the id handed back to the caller.
        Document document = documentService.forContent(title, filename, contentType, contentHash);

        TusClient client = new TusClient();
        client.setUploadCreationURL(uploadCreationUrl());
        client.enableResuming(urlStore);
        // Separate opt-in, and off by default: without it the fingerprint outlives the upload
        // it points at, and the next upload of the same bytes resumes a completed upload —
        // a PATCH at offset == length, which tusd answers with a 500.
        client.enableRemoveFingerprintOnSuccess();

        Map<String, String> metadata = new HashMap<>();
        metadata.put("documentId", document.getId());
        metadata.put("filename", filename);
        if (contentType != null) {
            metadata.put("filetype", contentType);
        }

        log.info("Server-side upload starting: documentId={} file={}", document.getId(), filename);
        TusExecutor executor = new TusExecutor() {
            @Override
            protected void makeAttempt() throws ProtocolException, IOException {
                uploadOnce(client, file, contentHash, metadata);
            }
        };
        executor.makeAttempts();

        log.info("Server-side upload finished: documentId={}", document.getId());
        return document.getId();
    }

    /**
     * One attempt at pushing the file, resuming from tusd's offset when there is one.
     *
     * <p>The {@link TusUpload} is built per attempt rather than shared across them, and this
     * matters: {@code TusUpload} opens a {@code FileInputStream} in its constructor, and
     * {@code TusUploader} marks that stream before each chunk. A reused upload therefore
     * carries a mark into the next attempt, where seeking to the resume offset calls
     * {@code reset()} — which a {@code FileInputStream} does not support, failing every retry.
     * A fresh stream sits at offset 0 with no mark, so the seek is a plain forward skip.
     */
    private void uploadOnce(TusClient client, Path file, String contentHash, Map<String, String> metadata)
            throws ProtocolException, IOException {

        TusUpload upload = new TusUpload(file.toFile());
        upload.setFingerprint(contentHash);
        upload.setMetadata(metadata);
        try {
            TusUploader uploader = client.resumeOrCreateUpload(upload);
            uploader.setChunkSize(CHUNK_SIZE);
            while (uploader.uploadChunk() > -1) {
                // progress = uploader.getOffset() / upload.getSize()
            }
            uploader.finish();
        } finally {
            // finish() closes the stream, but only on the way out of a successful upload.
            // Every other exit leaks the handle, which on Windows then blocks deleting the
            // staged file ("used by another process") and hides the error that got us here.
            upload.getInputStream().close();
        }
    }

    private java.net.URL uploadCreationUrl() throws IOException {
        try {
            return new URI(tusServerUrl).toURL();
        } catch (URISyntaxException | IllegalArgumentException e) {
            throw new IOException("Invalid tus.server-url: " + tusServerUrl, e);
        }
    }
}
