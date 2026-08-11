package me.ejoaliaj.spring_boot_tus_seaweedfs.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.Document;
import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.DocumentStatus;

public interface DocumentRepository extends JpaRepository<Document, String> {

    /**
     * Finds an unfinished record for exactly these bytes — the trace of an earlier upload
     * attempt that did not complete. See
     * {@link me.ejoaliaj.spring_boot_tus_seaweedfs.service.DocumentService#forContent}.
     */
    Optional<Document> findFirstByContentHashAndStatus(String contentHash, DocumentStatus status);
}
