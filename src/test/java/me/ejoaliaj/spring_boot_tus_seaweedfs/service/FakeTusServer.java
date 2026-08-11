package me.ejoaliaj.spring_boot_tus_seaweedfs.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * A minimal in-process stand-in for tusd, enough of the protocol to drive
 * {@link UploadService}: create (POST), offset query (HEAD) and append (PATCH).
 *
 * <p>It exists to make failure reproducible. A real tusd succeeds, and resuming only shows
 * its face after an attempt dies mid-transfer — so this server can be told to drop the
 * connection partway through a PATCH, then answer the next HEAD honestly with the offset it
 * actually kept. That is the exact situation the retry path has to handle.
 *
 * <p>It also records what it was asked to do ({@link #createCount()},
 * {@link #patchStartOffsets()}), which is what lets a test tell resuming apart from silently
 * starting over — both of which end with the right bytes stored.
 */
final class FakeTusServer {

    private static final String TUS_VERSION = "1.0.0";

    private final HttpServer server;
    private final Map<String, ByteArrayOutputStream> uploads = new ConcurrentHashMap<>();
    private final Map<String, Long> declaredLengths = new ConcurrentHashMap<>();
    private final List<Long> patchStartOffsets = new ArrayList<>();
    private final AtomicInteger createCount = new AtomicInteger();
    private final AtomicInteger uploadIds = new AtomicInteger();

    /** Bytes to accept before dropping the connection; -1 accepts everything. */
    private volatile long failAfterBytes = -1;

    /** When set, every request is refused, so an upload cannot make progress at all. */
    private volatile boolean rejectAll = false;

    private FakeTusServer(HttpServer server) {
        this.server = server;
    }

    static FakeTusServer start() throws IOException {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        FakeTusServer fake = new FakeTusServer(http);
        http.createContext("/files", fake::handle);
        http.setExecutor(null);
        http.start();
        return fake;
    }

    void stop() {
        server.stop(0);
    }

    String creationUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/files/";
    }

    /**
     * Makes the next PATCH keep only {@code bytes} of the upload and then hang up, as a
     * crashing or restarting tusd would. Cleared once it has fired, so the retry can finish.
     */
    void failAfterBytes(long bytes) {
        this.failAfterBytes = bytes;
    }

    /** Refuses everything, so every attempt fails and the upload gives up. */
    void rejectEverything() {
        this.rejectAll = true;
    }

    /** Clears recorded traffic and behaviour, so each test sees a fresh server. */
    synchronized void reset() {
        uploads.clear();
        declaredLengths.clear();
        patchStartOffsets.clear();
        createCount.set(0);
        failAfterBytes = -1;
        rejectAll = false;
    }

    /** How many uploads were created. More than one means a retry started over. */
    int createCount() {
        return createCount.get();
    }

    /** The Upload-Offset each PATCH began at. A non-zero entry is a resumed append. */
    synchronized List<Long> patchStartOffsets() {
        return List.copyOf(patchStartOffsets);
    }

    /** The bytes the server ended up holding for the single upload it was sent. */
    byte[] storedBytes() {
        return uploads.values().iterator().next().toByteArray();
    }

    private void handle(HttpExchange exchange) throws IOException {
        System.out.println("[faketusd] " + exchange.getRequestMethod() + " " + exchange.getRequestURI()
                + " offset=" + exchange.getRequestHeaders().getFirst("Upload-Offset")
                + " len=" + exchange.getRequestHeaders().getFirst("Content-Length"));
        exchange.getResponseHeaders().set("Tus-Resumable", TUS_VERSION);
        if (rejectAll) {
            respond(exchange, 500);
            return;
        }
        switch (methodOf(exchange)) {
            case "POST" -> create(exchange);
            case "HEAD" -> head(exchange);
            case "PATCH" -> patch(exchange);
            default -> respond(exchange, 405);
        }
    }

    /**
     * The method the client meant, which is not always the one it sent. {@code HttpURLConnection}
     * rejects PATCH outright, so the tus client falls back to POST carrying
     * {@code X-HTTP-Method-Override: PATCH} — as real tusd accepts. Dispatching on the raw method
     * instead sends every chunk to {@link #create}, which looks like a create storm and reports
     * itself as a write error on the client.
     */
    private static String methodOf(HttpExchange exchange) {
        String override = exchange.getRequestHeaders().getFirst("X-HTTP-Method-Override");
        return override != null && !override.isBlank() ? override : exchange.getRequestMethod();
    }

    private void create(HttpExchange exchange) throws IOException {
        String length = exchange.getRequestHeaders().getFirst("Upload-Length");
        if (length == null) {
            // Without this the parse below throws inside the handler, HttpServer hangs up, and
            // the client blames its own request body. Say what is actually wrong instead.
            respond(exchange, 400);
            return;
        }
        String id = "upload-" + uploadIds.incrementAndGet();
        uploads.put(id, new ByteArrayOutputStream());
        declaredLengths.put(id, Long.parseLong(length));
        createCount.incrementAndGet();
        exchange.getResponseHeaders().set("Location", creationUrl() + id);
        respond(exchange, 201);
    }

    private void head(HttpExchange exchange) throws IOException {
        String id = idOf(exchange);
        ByteArrayOutputStream stored = uploads.get(id);
        if (stored == null) {
            respond(exchange, 404);
            return;
        }
        exchange.getResponseHeaders().set("Upload-Offset", String.valueOf(stored.size()));
        exchange.getResponseHeaders().set("Upload-Length", String.valueOf(declaredLengths.get(id)));
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        respond(exchange, 200);
    }

    private void patch(HttpExchange exchange) throws IOException {
        String id = idOf(exchange);
        ByteArrayOutputStream stored = uploads.get(id);
        if (stored == null) {
            respond(exchange, 404);
            return;
        }

        long offset = Long.parseLong(exchange.getRequestHeaders().getFirst("Upload-Offset"));
        synchronized (this) {
            patchStartOffsets.add(offset);
        }
        if (offset != stored.size()) {
            respond(exchange, 409); // offset conflict, exactly as tusd would
            return;
        }

        long budget = failAfterBytes;
        boolean shouldFail = budget >= 0;
        byte[] buffer = new byte[8192];
        try (InputStream in = exchange.getRequestBody()) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (shouldFail && stored.size() + read > budget) {
                    // Keep what fits under the budget, then drop the connection mid-body.
                    int keep = (int) Math.max(0, budget - stored.size());
                    stored.write(buffer, 0, keep);
                    failAfterBytes = -1;
                    exchange.close();
                    return;
                }
                stored.write(buffer, 0, read);
            }
        }

        exchange.getResponseHeaders().set("Upload-Offset", String.valueOf(stored.size()));
        respond(exchange, 204);
    }

    private static String idOf(HttpExchange exchange) {
        String path = exchange.getRequestURI().getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static void respond(HttpExchange exchange, int status) throws IOException {
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }
}
