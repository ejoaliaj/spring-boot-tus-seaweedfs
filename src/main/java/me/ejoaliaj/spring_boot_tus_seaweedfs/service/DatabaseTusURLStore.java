package me.ejoaliaj.spring_boot_tus_seaweedfs.service;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import io.tus.java.client.TusURLStore;
import me.ejoaliaj.spring_boot_tus_seaweedfs.domain.TusUploadUrl;
import me.ejoaliaj.spring_boot_tus_seaweedfs.repository.TusUploadUrlRepository;

/**
 * A {@link TusURLStore} backed by the database, so an interrupted upload can still be
 * resumed after the application restarts.
 *
 * <p>The tus client asks this store for the URL it was given for a fingerprint. With the
 * in-memory store this mapping died with the JVM, which quietly made resuming a
 * best-effort affair: any restart turned the next attempt into a fresh upload of the whole
 * file, even though tusd still held the bytes. Persisting it is what makes the promise real.
 *
 * <p>A missing or unparseable entry returns {@code null}, which the client treats as
 * "never seen this file" and creates a new upload — the correct, safe fallback.
 */
@Component
public class DatabaseTusURLStore implements TusURLStore {

    private static final Logger log = LoggerFactory.getLogger(DatabaseTusURLStore.class);

    private final TusUploadUrlRepository repository;

    public DatabaseTusURLStore(TusUploadUrlRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void set(String fingerprint, URL url) {
        repository.save(new TusUploadUrl(fingerprint, url.toString()));
        log.debug("Stored tus upload URL for fingerprint={}", fingerprint);
    }

    @Override
    @Transactional(readOnly = true)
    public URL get(String fingerprint) {
        return repository.findById(fingerprint)
                .map(entry -> toUrl(fingerprint, entry.getUrl()))
                .orElse(null);
    }

    @Override
    @Transactional
    public void remove(String fingerprint) {
        repository.deleteById(fingerprint);
        log.debug("Removed tus upload URL for fingerprint={}", fingerprint);
    }

    private static URL toUrl(String fingerprint, String stored) {
        try {
            return new URI(stored).toURL();
        } catch (MalformedURLException | URISyntaxException | IllegalArgumentException e) {
            // Returning null makes the client start a fresh upload, which beats failing outright.
            log.warn("Discarding unusable stored upload URL '{}' for fingerprint={}", stored, fingerprint, e);
            return null;
        }
    }
}
