package me.ejoaliaj.spring_boot_tus_seaweedfs.dto.hook;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response tusd expects back from an HTTP hook. Only non-null fields are serialized,
 * so a plain {@link #proceed()} sends {@code {}} and tusd applies its defaults
 * (upload allowed, not stopped).
 *
 * @see <a href="https://tus.github.io/tusd/advanced-topics/hooks/">tusd HTTP hooks</a>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TusHookResponse {

    /** When set, replaces the HTTP response tusd sends back to the browser. */
    @JsonProperty("HTTPResponse")
    private HttpResponse httpResponse;

    /** Set true in {@code pre-create}/{@code pre-finish} to reject the upload. */
    @JsonProperty("RejectUpload")
    private Boolean rejectUpload;

    /** Set true to gracefully stop an in-progress upload (from {@code post-receive}). */
    @JsonProperty("StopUpload")
    private Boolean stopUpload;

    /** Allow the request to proceed unchanged. */
    public static TusHookResponse proceed() {
        return new TusHookResponse();
    }

    /** Reject an upload (e.g. from {@code pre-create}) with a status and message. */
    public static TusHookResponse reject(int statusCode, String message) {
        TusHookResponse response = new TusHookResponse();
        response.rejectUpload = Boolean.TRUE;
        response.httpResponse = new HttpResponse(
                statusCode,
                "{\"error\":\"" + message.replace("\"", "'") + "\"}",
                Map.of("Content-Type", "application/json"));
        return response;
    }

    public HttpResponse getHttpResponse() {
        return httpResponse;
    }

    public void setHttpResponse(HttpResponse httpResponse) {
        this.httpResponse = httpResponse;
    }

    public Boolean getRejectUpload() {
        return rejectUpload;
    }

    public void setRejectUpload(Boolean rejectUpload) {
        this.rejectUpload = rejectUpload;
    }

    public Boolean getStopUpload() {
        return stopUpload;
    }

    public void setStopUpload(Boolean stopUpload) {
        this.stopUpload = stopUpload;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class HttpResponse {

        @JsonProperty("StatusCode")
        private Integer statusCode;

        @JsonProperty("Body")
        private String body;

        @JsonProperty("Header")
        private Map<String, String> header;

        public HttpResponse() {
        }

        public HttpResponse(Integer statusCode, String body, Map<String, String> header) {
            this.statusCode = statusCode;
            this.body = body;
            this.header = header;
        }

        public Integer getStatusCode() {
            return statusCode;
        }

        public void setStatusCode(Integer statusCode) {
            this.statusCode = statusCode;
        }

        public String getBody() {
            return body;
        }

        public void setBody(String body) {
            this.body = body;
        }

        public Map<String, String> getHeader() {
            return header;
        }

        public void setHeader(Map<String, String> header) {
            this.header = header;
        }
    }
}
