package me.ejoaliaj.spring_boot_tus_seaweedfs.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.Document;
import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.DocumentStatus;
import me.ejoaliaj.spring_boot_tus_seaweedfs.repository.DocumentRepository;

/**
 * Owns the business record a file upload is attached to. This is the single place
 * where upload lifecycle transitions are persisted, whether the upload came from a
 * browser (via tusd hooks) or from the Java backend (via {@link UploadService}).
 */
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final DocumentRepository repository;

    public DocumentService(DocumentRepository repository) {
        this.repository = repository;
    }

    /** Creates a PENDING record before any bytes are uploaded, and returns it. */
    @Transactional
    public Document create(String title, String filename, String contentType) {
        return create(title, filename, contentType, null);
    }

    /**
     * Creates a PENDING record, recording the content fingerprint when it is known
     * (server-side uploads). {@code contentHash} is null for browser uploads.
     */
    @Transactional
    public Document create(String title, String filename, String contentType, String contentHash) {
        Document document = new Document(UUID.randomUUID().toString(), title, filename, contentType, contentHash);
        Document saved = repository.save(document);
        log.info("Document created: id={} filename={}", saved.getId(), filename);
        return saved;
    }

    /**
     * The record to attach an upload of {@code contentHash} to: the still-PENDING one for
     * those exact bytes if a previous attempt left one behind, otherwise a new record.
     *
     * <p>This is what keeps resuming coherent. The tus resume key is the content hash, so a
     * retried upload of the same file resumes the tus upload the first attempt created — and
     * that upload carries the <em>first</em> attempt's {@code documentId} in its metadata,
     * which is what {@code post-finish} will mark READY. Minting a fresh record per attempt
     * would strand it: the caller holds an id that never leaves PENDING, while a different
     * row goes READY.
     *
     * <p>A PENDING record is only ever reused, never a READY one, so re-uploading a file that
     * already completed still produces a separate record. Reuse keeps the original title and
     * filename.
     */
    @Transactional
    public Document forContent(String title, String filename, String contentType, String contentHash) {
        return repository.findFirstByContentHashAndStatus(contentHash, DocumentStatus.PENDING)
                .map(existing -> {
                    log.info("Resuming into existing pending document: id={} filename={}",
                            existing.getId(), existing.getFilename());
                    return existing;
                })
                .orElseGet(() -> create(title, filename, contentType, contentHash));
    }

    @Transactional(readOnly = true)
    public Optional<Document> find(String id) {
        return repository.findById(id);
    }

    @Transactional(readOnly = true)
    public List<Document> findAll() {
        return repository.findAll();
    }

    /** True when the document exists and is still PENDING — the pre-create gate. */
    @Transactional(readOnly = true)
    public boolean isPending(String id) {
        return repository.findById(id).map(Document::isPending).orElse(false);
    }

    /** Called from the {@code post-finish} hook once the file is fully in SeaweedFS. */
    @Transactional
    public void markReady(String documentId, String tusUploadId, String s3Key, Long size) {
        repository.findById(documentId).ifPresentOrElse(
                document -> {
                    document.markReady(tusUploadId, s3Key, size);
                    repository.save(document);
                    log.info("Document ready: id={} s3Key={} size={}", documentId, s3Key, size);
                },
                () -> log.warn("post-finish for unknown documentId={} (tusUploadId={})", documentId, tusUploadId));
    }

    /** Called from the {@code post-terminate} hook when the client cancels. */
    @Transactional
    public void markCancelled(String documentId) {
        repository.findById(documentId).ifPresent(document -> {
            document.markCancelled();
            repository.save(document);
            log.info("Document cancelled: id={}", documentId);
        });
    }
}
