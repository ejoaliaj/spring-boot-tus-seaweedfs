package me.ejoaliaj.spring_boot_tus_seaweedfs.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.Document;

public interface DocumentRepository extends JpaRepository<Document, String> {
}
