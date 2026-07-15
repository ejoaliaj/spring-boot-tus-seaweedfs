package me.ejoaliaj.spring_boot_tus_seaweedfs.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.tus.java.client.TusURLMemoryStore;
import io.tus.java.client.TusURLStore;

/**
 * Wiring for the Java-side tus client used by {@link me.ejoaliaj.spring_boot_tus_seaweedfs.service.UploadService}
 * for server-to-server uploads.
 *
 * <p>The store maps an upload fingerprint to the URL tusd assigned it. Exposing it as a
 * <strong>singleton bean</strong> — instead of creating a new one per upload — is what
 * makes resume work across separate calls: the earlier upload URL is still found on a
 * later attempt. This is the exact bug the original per-request {@code new TusURLMemoryStore()}
 * had.
 *
 * <p>Note: {@link TusURLMemoryStore} still lives only in memory, so it does not survive a
 * JVM restart. For durable resume across restarts, back this with a file or database by
 * implementing {@link TusURLStore}.
 */
@Configuration
public class TusClientConfig {

    @Bean
    public TusURLStore tusUrlStore() {
        return new TusURLMemoryStore();
    }
}
