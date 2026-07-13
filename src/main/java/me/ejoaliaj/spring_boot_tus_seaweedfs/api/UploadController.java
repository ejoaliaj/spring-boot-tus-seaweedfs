package me.ejoaliaj.spring_boot_tus_seaweedfs.api;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.tus.java.client.ProtocolException;
import me.ejoaliaj.spring_boot_tus_seaweedfs.dto.MultipartUploadBody;
import me.ejoaliaj.spring_boot_tus_seaweedfs.service.UploadService;

@RestController
@RequestMapping("/uploads")
public class UploadController {

    private final UploadService uploadService;

    public UploadController(UploadService uploadService) {
        this.uploadService = uploadService;
    }

    @PostMapping
    public ResponseEntity<String> upload(@ModelAttribute MultipartUploadBody body) {
        try {
            String uploadUrl = uploadService.upload(body);
            return ResponseEntity.ok(uploadUrl);
        } catch (IOException | ProtocolException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Upload failed: " + e.getMessage());
        }
    }
}