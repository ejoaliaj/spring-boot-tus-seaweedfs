package me.ejoaliaj.spring_boot_tus_seaweedfs.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import me.ejoaliaj.spring_boot_tus_seaweedfs.dto.CreateDocumentRequest;
import me.ejoaliaj.spring_boot_tus_seaweedfs.dto.DocumentResponse;
import me.ejoaliaj.spring_boot_tus_seaweedfs.service.DocumentService;

/**
 * Business API the browser calls <em>before</em> uploading a file. It creates the
 * PENDING record and returns its id, which the frontend then passes to tus as the
 * {@code documentId} metadata. The file bytes never touch this controller — they go
 * straight to tusd — but all the associated business data is captured here.
 */
@RestController
@RequestMapping("/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping
    public ResponseEntity<DocumentResponse> create(@RequestBody CreateDocumentRequest request) {
        var document = documentService.create(request.title(), request.filename(), request.contentType());
        return ResponseEntity.status(HttpStatus.CREATED).body(DocumentResponse.from(document));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentResponse> get(@PathVariable String id) {
        return documentService.find(id)
                .map(DocumentResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping
    public List<DocumentResponse> list() {
        return documentService.findAll().stream().map(DocumentResponse::from).toList();
    }
}
