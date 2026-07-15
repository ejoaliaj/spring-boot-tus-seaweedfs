package me.ejoaliaj.spring_boot_tus_seaweedfs.service;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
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
 * Server-to-server uploads: when a file originates on the Java backend (batch jobs,
 * migrations, service-to-service) rather than a browser, this pushes it into the same
 * tusd server the browser uses. Because it goes through tusd, the same
 * {@code pre-create}/{@code post-finish} hooks fire, so the {@link Document} is created
 * PENDING here and flipped to READY by the hook — identical lifecycle to a browser upload.
 *
 * <p>Resumability is real here because the {@link TusURLStore}
 * is a shared singleton bean, so a retried upload finds the URL tusd previously assigned.
 */
@Service
public class UploadService {

    private static final Logger log = LoggerFactory.getLogger(UploadService.class);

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
     * Uploads a file already present on the server to tusd, attached to a new Document.
     *
     * @return the id of the created {@link Document}; the {@code post-finish} hook marks it READY.
     */
    public String uploadFile(File file, String title, String filename, String contentType)
            throws IOException, ProtocolException {

        // Java's HTTP client turns a redirected POST into a GET unless this is set.
        System.setProperty("http.strictPostRedirect", "true");

        // 1. Fingerprint the bytes, then create the business record (storing the hash so
        //    identical content is detectable later) so the pre-create hook can validate it.
        String contentHash = FileFingerprint.of(file);
        Document document = documentService.create(title, filename, contentType, contentHash);

        // 2. Configure the client against tusd, resuming via the shared store.
        TusClient client = new TusClient();
        client.setUploadCreationURL(new URL(tusServerUrl));
        client.enableResuming(urlStore);

        // 3. Describe the upload. documentId links it to the record; a content-based
        //    fingerprint (SHA-256 of the bytes) is the resume key, so re-uploading the
        //    same file resumes the existing tusd upload instead of starting a new one.
        TusUpload upload = new TusUpload(file);
        upload.setFingerprint(contentHash);
        Map<String, String> metadata = new HashMap<>();
        metadata.put("documentId", document.getId());
        metadata.put("filename", filename);
        if (contentType != null) {
            metadata.put("filetype", contentType);
        }
        upload.setMetadata(metadata);

        // 4. Upload with automatic retry; TusExecutor resumes from the last offset on error.
        log.info("Server-side upload starting: documentId={} file={}", document.getId(), filename);
        TusExecutor executor = new TusExecutor() {
            @Override
            protected void makeAttempt() throws ProtocolException, IOException {
                TusUploader uploader = client.resumeOrCreateUpload(upload);
                uploader.setChunkSize(1024 * 1024);
                while (uploader.uploadChunk() > -1) {
                    // progress = uploader.getOffset() / upload.getSize()
                }
                uploader.finish();
            }
        };
        executor.makeAttempts();

        log.info("Server-side upload finished: documentId={}", document.getId());
        return document.getId();
    }
}
