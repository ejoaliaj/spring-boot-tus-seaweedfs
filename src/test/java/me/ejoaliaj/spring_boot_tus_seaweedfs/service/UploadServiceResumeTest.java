package me.ejoaliaj.spring_boot_tus_seaweedfs.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.tus.java.client.ProtocolException;
import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.Document;
import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.DocumentStatus;

/**
 * Covers the behaviour that only appears when an upload goes wrong: resuming, and releasing
 * the staged file afterwards. The happy path exercises neither.
 */
@SpringBootTest
class UploadServiceResumeTest {

    private static final int CONTENT_SIZE = 3 * 1024 * 1024; // spans several 1 MB chunks
    private static final long FAIL_AT = 1024 * 1024;

    private static FakeTusServer tusd;

    @Autowired
    private UploadService uploadService;

    @Autowired
    private DocumentService documentService;

    @BeforeAll
    static void startTusd() throws IOException {
        tusd = FakeTusServer.start();
    }

    @AfterAll
    static void stopTusd() {
        tusd.stop();
    }

    @DynamicPropertySource
    static void tusProperties(DynamicPropertyRegistry registry) {
        registry.add("tus.server-url", () -> tusd.creationUrl());
    }

    @BeforeEach
    void resetTusd() {
        tusd.reset();
    }

    /**
     * The heart of it: an attempt dies partway, and the retry continues from the offset the
     * server kept instead of starting a new upload. Both outcomes store the right bytes, so
     * the create count and the PATCH offsets are what tell them apart.
     */
    @Test
    void resumesFromTheServersOffsetAfterAFailedAttempt() throws Exception {
        byte[] content = randomBytes();
        try (StagedUpload staged = StagedUpload.stage(new ByteArrayInputStream(content))) {
            tusd.failAfterBytes(FAIL_AT);

            String documentId = uploadService.upload(
                    staged.path(), staged.contentHash(), "resume test", "resume.bin", "application/octet-stream");

            assertThat(tusd.storedBytes())
                    .as("the file must survive being uploaded in two halves, byte for byte")
                    .isEqualTo(content);
            assertThat(tusd.createCount())
                    .as("a second created upload would mean it restarted rather than resumed")
                    .isEqualTo(1);
            assertThat(tusd.patchStartOffsets())
                    .as("the retry should append from where the failure left off, not from zero")
                    .contains(FAIL_AT);
            assertThat(documentId).isNotBlank();
        }
    }

    /**
     * The retry above reuses the record the first attempt created, because the tus upload it
     * resumes carries that first documentId in its metadata — a fresh record would be left
     * PENDING forever while post-finish marked a different one READY.
     */
    @Test
    void reusesThePendingRecordForTheSameContent() throws Exception {
        byte[] content = randomBytes();
        try (StagedUpload staged = StagedUpload.stage(new ByteArrayInputStream(content))) {
            Document first = documentService.forContent(
                    "first", "a.bin", "application/octet-stream", staged.contentHash());
            Document second = documentService.forContent(
                    "second", "b.bin", "application/octet-stream", staged.contentHash());

            assertThat(second.getId()).isEqualTo(first.getId());
            assertThat(second.getStatus()).isEqualTo(DocumentStatus.PENDING);
        }
    }

    /**
     * Regression test for the reported failure: a failed upload used to leave the tus client's
     * FileInputStream open, and Windows then refused to delete the staged file underneath it
     * ("The process cannot access the file because it is being used by another process").
     */
    @Test
    void releasesTheStagedFileWhenTheUploadFails() throws Exception {
        byte[] content = randomBytes();
        try (StagedUpload staged = StagedUpload.stage(new ByteArrayInputStream(content))) {
            tusd.rejectEverything();

            assertThatThrownBy(() -> uploadService.upload(
                    staged.path(), staged.contentHash(), "doomed", "doomed.bin", "application/octet-stream"))
                    .isInstanceOfAny(IOException.class, ProtocolException.class);

            assertThat(Files.deleteIfExists(staged.path()))
                    .as("the staged file must be deletable after a failure, i.e. no handle left open")
                    .isTrue();
        }
    }

    private static byte[] randomBytes() {
        byte[] content = new byte[CONTENT_SIZE];
        new Random().nextBytes(content);
        return content;
    }
}
