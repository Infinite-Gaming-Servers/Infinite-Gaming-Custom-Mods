package dev.igs.recovery.bridge;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsExchange;
import com.sun.net.httpserver.HttpsParameters;
import com.sun.net.httpserver.HttpsServer;
import dev.igs.recovery.DeliveryWorker;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.net.ssl.SSLContext;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import javax.net.ssl.SSLPeerUnverifiedException;

/** Dedicated loopback staging service. Only explicitly enrolled mTLS leaf certificates select a realm. */
public final class PrivateBridge implements AutoCloseable {
    private static final Pattern ROUTE = Pattern.compile(
        "/v1/players/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})/deliver");
    private final HttpsServer server;
    private final ThreadPoolExecutor executor;

    public PrivateBridge(InetSocketAddress bind, SSLContext tls, Map<X509Certificate,DeliveryWorker> enrolled) throws IOException {
        Objects.requireNonNull(tls);
        if (bind.getAddress()==null || !bind.getAddress().isLoopbackAddress()) {
            throw new IllegalArgumentException("Bridge staging requires a loopback bind");
        }
        Map<X509Certificate,DeliveryWorker> identities = Map.copyOf(enrolled);
        if (identities.isEmpty() || identities.size()>128) {
            throw new IllegalArgumentException("Explicit authenticated backend identities required");
        }
        server = HttpsServer.create(bind,16);
        executor = new ThreadPoolExecutor(2,2,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(32),
                new ThreadPoolExecutor.AbortPolicy());
        server.setHttpsConfigurator(new HttpsConfigurator(tls) {
            @Override public void configure(HttpsParameters parameters) {
                var ssl = getSSLContext().getDefaultSSLParameters();
                var protocols = new ArrayList<String>();
                for (String version : ssl.getProtocols()) {
                    if (version.equals("TLSv1.3") || version.equals("TLSv1.2")) protocols.add(version);
                }
                ssl.setProtocols(protocols.toArray(String[]::new));
                ssl.setNeedClientAuth(true);
                parameters.setSSLParameters(ssl);
            }
        });
        server.setExecutor(executor);
        server.createContext("/", exchange -> handle(exchange,identities));
    }

    private static void handle(HttpExchange exchange, Map<X509Certificate,DeliveryWorker> identities) throws IOException {
        try (exchange) {
            Certificate[] peer;
            try {
                if (!(exchange instanceof HttpsExchange https)) { reply(exchange,403,"FORBIDDEN"); return; }
                peer = https.getSSLSession().getPeerCertificates();
            } catch (SSLPeerUnverifiedException e) {
                reply(exchange,403,"FORBIDDEN"); return;
            }
            if (peer.length==0 || !(peer[0] instanceof X509Certificate leaf) || !identities.containsKey(leaf)) {
                reply(exchange,403,"FORBIDDEN"); return;
            }
            var path = ROUTE.matcher(exchange.getRequestURI().getRawPath());
            if (exchange.getRequestURI().getRawQuery()!=null || !path.matches()) {
                reply(exchange,404,"NOT_FOUND"); return;
            }
            if (!"POST".equals(exchange.getRequestMethod())) {
                reply(exchange,405,"METHOD"); return;
            }
            var framing = exchange.getRequestHeaders();
            var lengths = framing.get("Content-Length");
            if (framing.containsKey("Transfer-Encoding") ||
                    (lengths!=null && (lengths.size()!=1 || !"0".equals(lengths.get(0))))) {
                reply(exchange,400,"NO_BODY"); return;
            }
            try {
                var result = identities.get(leaf).deliverOne(UUID.fromString(path.group(1)),30);
                reply(exchange,switch(result) {
                    case EMPTY, DELIVERED -> 200;
                    case RETRY -> 503;
                    case CONFLICT -> 409;
                },result.name());
            } catch (SQLException e) {
                // Do not serialize database details, tokens, or challenge/owner information.
                reply(exchange,503,"RETRY");
            }
        }
    }

    private static void reply(HttpExchange exchange,int status,String line) throws IOException {
        byte[] encoded = (line+"\n").getBytes(StandardCharsets.US_ASCII);
        exchange.getResponseHeaders().set("Content-Type","text/plain; charset=us-ascii");
        exchange.getResponseHeaders().set("Cache-Control","no-store");
        exchange.sendResponseHeaders(status,encoded.length);
        exchange.getResponseBody().write(encoded);
    }

    public void start() { server.start(); }
    public int port() { return server.getAddress().getPort(); }
    @Override public void close() {
        try { server.stop(1); } finally { executor.shutdownNow(); }
    }
}
