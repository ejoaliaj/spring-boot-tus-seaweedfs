package me.ejoaliaj.spring_boot_tus_seaweedfs.api;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.tus.java.client.ProtocolException;
import me.ejoaliaj.spring_boot_tus_seaweedfs.dto.MultipartUploadBody;
import me.ejoaliaj.spring_boot_tus_seaweedfs.service.StagedUpload;
import me.ejoaliaj.spring_boot_tus_seaweedfs.service.UploadService;

/**
 * Takes an ordinary multipart POST from the browser and pushes the bytes into tusd itself,
 * so the frontend needs to know nothing about the tus protocol.
 *
 * <p>The request blocks until tusd has every byte. If it fails, the browser re-posts the
 * file and the server-to-tusd leg picks up from the offset tusd already holds rather than
 * starting over — see {@link UploadService}. The browser-to-server leg has no such luxury:
 * those bytes are re-sent in full, because nothing durable ever held them.
 */
@RestController
@RequestMapping("/uploads")
public class UploadController {

    private static final Logger log = LoggerFactory.getLogger(UploadController.class);

    private final UploadService uploadService;

    public UploadController(UploadService uploadService) {
        this.uploadService = uploadService;
    }

    @PostMapping
    public ResponseEntity<String> upload(@ModelAttribute MultipartUploadBody body) {
        var multipart = body.getFile();
        String filename = body.getFileName() != null && !body.getFileName().isBlank()
                ? body.getFileName()
                : multipart.getOriginalFilename();

        // Staged to disk because tus resumes by re-reading from an offset, which a one-shot
        // request stream cannot do. Fingerprinted in the same pass.
        try (StagedUpload staged = StagedUpload.stage(multipart.getInputStream())) {
            String documentId = uploadService.upload(
                    staged.path(), staged.contentHash(), body.getTitle(), filename, multipart.getContentType());
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(documentId);
        } catch (IOException | ProtocolException e) {
            log.error("Server-side upload failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Upload failed: " + e.getMessage());
        }
    }
}
