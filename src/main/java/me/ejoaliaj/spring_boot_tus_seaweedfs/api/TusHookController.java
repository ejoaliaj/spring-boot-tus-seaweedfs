package me.ejoaliaj.spring_boot_tus_seaweedfs.api;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import me.ejoaliaj.spring_boot_tus_seaweedfs.dto.hook.TusHookRequest;
import me.ejoaliaj.spring_boot_tus_seaweedfs.dto.hook.TusHookResponse;
import me.ejoaliaj.spring_boot_tus_seaweedfs.service.DocumentService;

/**
 * Receives tusd HTTP hooks. tusd speaks the resumable protocol directly with the
 * uploader (browser or the Java backend) and streams bytes into SeaweedFS over S3;
 * this controller is invoked only at lifecycle boundaries so Spring can enforce
 * business rules and persist state. The link between an upload and its business
 * record is the {@code documentId} tus metadata.
 *
 * <ul>
 *   <li>{@code pre-create}    — require a valid, still-PENDING {@code documentId}.</li>
 *   <li>{@code post-finish}   — file fully stored; mark the Document READY.</li>
 *   <li>{@code post-terminate}— client canceled; mark the Document CANCELLED.</li>
 * </ul>
 *
 * Enabled tusd-side with
 * {@code -hooks-http=http://app:8082/tus/hooks -hooks-enabled-events=pre-create,post-finish,post-terminate}.
 */
@RestController
@RequestMapping("/tus")
public class TusHookController {

    private static final Logger log = LoggerFactory.getLogger(TusHookController.class);

    /** tus metadata key carrying the pre-created {@link me.ejoaliaj.spring_boot_tus_seaweedfs.domain.Document} id. */
    private static final String DOCUMENT_ID = "documentId";

    private final DocumentService documentService;

    /** Object prefix configured on tusd via {@code -s3-object-prefix}; part of the S3 key. */
    @Value("${tus.s3-object-prefix:uploads/}")
    private String objectPrefix;

    public TusHookController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping(value = "/hooks", produces = MediaType.APPLICATION_JSON_VALUE)
    public TusHookResponse handle(@RequestBody TusHookRequest request) {
        String type = request.getType();
        log.debug("tusd hook received: {}", type);
        if (type == null) {
            return TusHookResponse.proceed();
        }
        return switch (type) {
            case "pre-create" -> onPreCreate(request);
            case "post-finish" -> onPostFinish(request);
            case "post-terminate" -> onPostTerminate(request);
            default -> TusHookResponse.proceed();
        };
    }

    /**
     * Gate for new uploads. The uploader must reference a Document that exists and is
     * still PENDING; rejecting here stops tusd before any S3 objects are allocated.
     */
    private TusHookResponse onPreCreate(TusHookRequest request) {
        String documentId = metadataValue(request, DOCUMENT_ID);
        if (documentId == null || documentId.isBlank()) {
            return TusHookResponse.reject(400, "documentId metadata is required");
        }
        if (!documentService.isPending(documentId)) {
            return TusHookResponse.reject(409, "no pending document for id " + documentId);
        }
        return TusHookResponse.proceed();
    }

    /** The upload is fully assembled in SeaweedFS; link it to its Document. */
    private TusHookResponse onPostFinish(TusHookRequest request) {
        TusHookRequest.Upload upload = uploadOf(request);
        String documentId = metadataValue(request, DOCUMENT_ID);
        if (upload != null && documentId != null) {
            documentService.markReady(
                    documentId,
                    upload.getId(),
                    objectPrefix + upload.getId(),
                    upload.getSize());
        }
        return TusHookResponse.proceed();
    }

    private TusHookResponse onPostTerminate(TusHookRequest request) {
        String documentId = metadataValue(request, DOCUMENT_ID);
        if (documentId != null) {
            documentService.markCancelled(documentId);
        }
        return TusHookResponse.proceed();
    }

    private static TusHookRequest.Upload uploadOf(TusHookRequest request) {
        return request.getEvent() != null ? request.getEvent().getUpload() : null;
    }

    private static String metadataValue(TusHookRequest request, String key) {
        TusHookRequest.Upload upload = uploadOf(request);
        Map<String, String> metadata = upload != null ? upload.getMetaData() : null;
        return metadata != null ? metadata.get(key) : null;
    }
}
