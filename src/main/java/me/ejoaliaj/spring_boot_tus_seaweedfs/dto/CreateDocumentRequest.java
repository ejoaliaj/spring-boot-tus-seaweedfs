package me.ejoaliaj.spring_boot_tus_seaweedfs.dto;

/**
 * Business payload sent to {@code POST /documents} before an upload begins. Extend
 * with whatever fields your domain needs to capture alongside the file.
 */
public record CreateDocumentRequest(String title, String filename, String contentType) {
}
