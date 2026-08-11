package me.ejoaliaj.spring_boot_tus_seaweedfs.dto.hook;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Body that tusd POSTs to the configured {@code -hooks-http} endpoint.
 * <p>
 * tusd serializes with PascalCase keys, so every field is bound explicitly with
 * {@link JsonProperty}. Unknown fields are ignored so newer tusd versions that add
 * keys do not break deserialization.
 *
 * @see <a href="https://tus.github.io/tusd/advanced-topics/hooks/">tusd HTTP hooks</a>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class TusHookRequest {

    /** Hook name, e.g. {@code pre-create}, {@code post-finish}, {@code post-terminate}. */
    @JsonProperty("Type")
    private String type;

    @JsonProperty("Event")
    private Event event;

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Event getEvent() {
        return event;
    }

    public void setEvent(Event event) {
        this.event = event;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Event {

        @JsonProperty("Upload")
        private Upload upload;

        @JsonProperty("HTTPRequest")
        private HttpRequest httpRequest;

        public Upload getUpload() {
            return upload;
        }

        public void setUpload(Upload upload) {
            this.upload = upload;
        }

        public HttpRequest getHttpRequest() {
            return httpRequest;
        }

        public void setHttpRequest(HttpRequest httpRequest) {
            this.httpRequest = httpRequest;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Upload {

        /** Upload id; also the S3 object key (after any configured object prefix). */
        @JsonProperty("ID")
        private String id;

        @JsonProperty("Size")
        private long size;

        @JsonProperty("Offset")
        private long offset;

        /** Client-supplied tus metadata, e.g. {@code filename}, {@code filetype}. */
        @JsonProperty("MetaData")
        private Map<String, String> metaData;

        @JsonProperty("Storage")
        private Map<String, Object> storage;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public long getSize() {
            return size;
        }

        public void setSize(long size) {
            this.size = size;
        }

        public long getOffset() {
            return offset;
        }

        public void setOffset(long offset) {
            this.offset = offset;
        }

        public Map<String, String> getMetaData() {
            return metaData;
        }

        public void setMetaData(Map<String, String> metaData) {
            this.metaData = metaData;
        }

        public Map<String, Object> getStorage() {
            return storage;
        }

        public void setStorage(Map<String, Object> storage) {
            this.storage = storage;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class HttpRequest {

        @JsonProperty("Method")
        private String method;

        @JsonProperty("URI")
        private String uri;

        @JsonProperty("RemoteAddr")
        private String remoteAddr;

        /** Client request headers, each a list of values (HTTP allows repeats). */
        @JsonProperty("Header")
        private Map<String, List<String>> header;

        public String getMethod() {
            return method;
        }

        public void setMethod(String method) {
            this.method = method;
        }

        public String getUri() {
            return uri;
        }

        public void setUri(String uri) {
            this.uri = uri;
        }

        public String getRemoteAddr() {
            return remoteAddr;
        }

        public void setRemoteAddr(String remoteAddr) {
            this.remoteAddr = remoteAddr;
        }

        public Map<String, List<String>> getHeader() {
            return header;
        }

        public void setHeader(Map<String, List<String>> header) {
            this.header = header;
        }
    }
}
