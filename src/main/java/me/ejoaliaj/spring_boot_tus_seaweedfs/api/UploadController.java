package me.ejoaliaj.spring_boot_tus_seaweedfs.api;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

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
import me.ejoaliaj.spring_boot_tus_seaweedfs.service.UploadService;

/**
 * Service receives a file and pushes it into tusd itself via {@link UploadService}
 * (using the Java tus client).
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
        // The tus client resumes from a seekable File, so stage the upload to disk first.
        File temp = null;
        try {
            var multipart = body.getFile();
            String filename = body.getFileName() != null && !body.getFileName().isBlank()
                    ? body.getFileName()
                    : multipart.getOriginalFilename();

            temp = File.createTempFile("server-upload-", ".tmp");
            multipart.transferTo(temp);

            String documentId = uploadService.uploadFile(
                    temp, body.getTitle(), filename, multipart.getContentType());
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(documentId);
        } catch (IOException | ProtocolException e) {
            log.error("Server-side upload failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Upload failed: " + e.getMessage());
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp.toPath());
                } catch (IOException e) {
                    log.warn("Could not delete temp file {}", temp, e);
                }
            }
        }
    }
}
