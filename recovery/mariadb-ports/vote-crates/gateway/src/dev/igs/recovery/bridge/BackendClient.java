package dev.igs.recovery.bridge;

import dev.igs.recovery.DeliveryWorker;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import javax.net.ssl.SSLContext;

/** Java's normal HTTPS hostname and mTLS validation; no automatic retries or redirects. */
public final class BackendClient {
    private final HttpClient http;
    private final URI endpoint;
    public BackendClient(URI endpoint,SSLContext tls) {
        if (endpoint==null || !"https".equals(endpoint.getScheme()) || endpoint.getHost()==null || endpoint.getPort()<=0
                || endpoint.getUserInfo()!=null || endpoint.getRawQuery()!=null || endpoint.getRawFragment()!=null
                || !(endpoint.getRawPath().isEmpty() || "/".equals(endpoint.getRawPath()))) {
            throw new IllegalArgumentException("Explicit HTTPS bridge origin required");
        }
        this.endpoint=endpoint;
        var options=Objects.requireNonNull(tls).getDefaultSSLParameters();
        options.setEndpointIdentificationAlgorithm("HTTPS");
        http = HttpClient.newBuilder().sslContext(tls).sslParameters(options).connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    /** Only call for a UUID that the game integration has already verified as a live player. */
    public DeliveryWorker.Result deliver(UUID player) throws IOException,InterruptedException {
        var req = HttpRequest.newBuilder(endpoint.resolve("/v1/players/"+Objects.requireNonNull(player)+"/deliver"))
                .timeout(Duration.ofSeconds(8)).POST(HttpRequest.BodyPublishers.noBody()).build();
        var result = http.send(req,HttpResponse.BodyHandlers.ofInputStream());
        try (var body = result.body()) {
            long length = result.headers().firstValueAsLong("Content-Length").orElse(-1L);
            if (length<1 || length>32) throw new IOException("Unexpected HTTPS bridge response size");
            byte[] bytes = body.readNBytes((int)length);
            if (bytes.length!=length) throw new IOException("Incomplete HTTPS bridge response");
            String response=new String(bytes,StandardCharsets.US_ASCII);
            return switch (result.statusCode()) {
                case 200 -> {
                    if ("EMPTY\n".equals(response)) yield DeliveryWorker.Result.EMPTY;
                    if ("DELIVERED\n".equals(response)) yield DeliveryWorker.Result.DELIVERED;
                    throw new IOException("Invalid HTTPS bridge result");
                }
                case 409 -> DeliveryWorker.Result.CONFLICT;
                case 503 -> DeliveryWorker.Result.RETRY;
                default -> throw new IOException("HTTPS bridge request refused");
            };
        }
    }
}
