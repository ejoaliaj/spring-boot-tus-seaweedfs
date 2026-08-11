package me.ejoaliaj.spring_boot_tus_seaweedfs.config;

import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;

/**
 * JVM-wide setup for the tus client used by
 * {@link me.ejoaliaj.spring_boot_tus_seaweedfs.service.UploadService}.
 *
 * <p>The fingerprint-to-URL store that makes resuming work is
 * {@link me.ejoaliaj.spring_boot_tus_seaweedfs.service.DatabaseTusURLStore}, a component in
 * its own right. It replaced a {@code TusURLMemoryStore} bean, which lost every in-flight
 * upload URL on restart.
 */
@Configuration
public class TusClientConfig {

    /**
     * Without this, Java's HTTP stack silently downgrades a redirected POST to a GET, which
     * would turn upload creation into a no-op. It is a global property, so set it once at
     * startup rather than on every upload.
     */
    @PostConstruct
    void enableStrictPostRedirect() {
        System.setProperty("http.strictPostRedirect", "true");
    }
}
