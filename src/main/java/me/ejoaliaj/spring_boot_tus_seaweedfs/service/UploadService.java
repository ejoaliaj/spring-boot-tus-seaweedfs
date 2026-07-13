package me.ejoaliaj.spring_boot_tus_seaweedfs.service;

import java.io.IOException;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import io.tus.java.client.ProtocolException;
import io.tus.java.client.TusClient;
import io.tus.java.client.TusExecutor;
import io.tus.java.client.TusURLMemoryStore;
import io.tus.java.client.TusUpload;
import io.tus.java.client.TusUploader;
import me.ejoaliaj.spring_boot_tus_seaweedfs.dto.MultipartUploadBody;

/**
 * Uploads a file to a tus endpoint, mirroring {@code example.Main} but sourcing
 * the data from a {@link MultipartFile} instead of a file on disk.
 */
@Service
public class UploadService {

    private static final String UPLOAD_CREATION_URL = "http://[::]:8080/files/";

    /**
     * Uploads the file carried by the given request body to the tus endpoint.
     *
     * @param body the request body holding the chosen file and its name
     * @return the URL where the upload is available on the tus server
     */
    public String upload(MultipartUploadBody body) throws IOException, ProtocolException {
        // When Java's HTTP client follows a redirect for a POST request, it will change the
        // method from POST to GET which can be disabled using following system property.
        // If you do not enable strict redirects, the tus-java-client will not follow any
        // redirects but still work correctly.
        System.setProperty("http.strictPostRedirect", "true");

        // Create a new TusClient instance
        final TusClient client = new TusClient();

        // Configure tus HTTP endpoint. This URL will be used for creating new uploads
        // using the Creation extension
        client.setUploadCreationURL(new URL(UPLOAD_CREATION_URL));

        // Enable resumable uploads by storing the upload URL in memory
        client.enableResuming(new TusURLMemoryStore());

        final MultipartFile file = body.getFile();

        // A MultipartFile is not backed by a java.io.File, so build the TusUpload from its
        // InputStream. We must supply the size and a stable fingerprint ourselves.
        final String fileName = resolveFileName(body);
        final TusUpload upload = new TusUpload();
        upload.setInputStream(file.getInputStream());
        upload.setSize(file.getSize());
        upload.setFingerprint(fileName);

        // Expose the original file name to the server via tus metadata.
        final Map<String, String> metadata = new HashMap<>();
        metadata.put("filename", fileName);
        upload.setMetadata(metadata);

        System.out.println("Starting upload...");

        // We wrap our uploading code in the TusExecutor class which will automatically catch
        // exceptions and issue retries with small delays between them and take fully
        // advantage of tus' resumability to offer more reliability.
        // This step is optional but highly recommended.
        final String[] uploadUrl = new String[1];
        TusExecutor executor = new TusExecutor() {
            @Override
            protected void makeAttempt() throws ProtocolException, IOException {
                // First try to resume an upload. If that's not possible we will create a new
                // upload and get a TusUploader in return. This class is responsible for opening
                // a connection to the remote server and doing the uploading.
                TusUploader uploader = client.resumeOrCreateUpload(upload);

                // Upload the file in chunks of 1KB sizes.
                uploader.setChunkSize(1024);

                // Upload the file as long as data is available. Once the
                // file has been fully uploaded the method will return -1
                do {
                    // Calculate the progress using the total size of the uploading file and
                    // the current offset.
                    long totalBytes = upload.getSize();
                    long bytesUploaded = uploader.getOffset();
                    double progress = (double) bytesUploaded / totalBytes * 100;

                    System.out.printf("Upload at %06.2f%%.\n", progress);
                } while (uploader.uploadChunk() > -1);

                // Allow the HTTP connection to be closed and cleaned up
                uploader.finish();

                System.out.println("Upload finished.");
                uploadUrl[0] = uploader.getUploadURL().toString();
                System.out.format("Upload available at: %s", uploadUrl[0]);
            }
        };
        executor.makeAttempts();

        return uploadUrl[0];
    }

    private String resolveFileName(MultipartUploadBody body) {
        if (body.getFileName() != null && !body.getFileName().isBlank()) {
            return body.getFileName();
        }
        return body.getFile().getOriginalFilename();
    }
}