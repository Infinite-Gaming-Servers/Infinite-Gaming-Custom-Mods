package dev.igs.recovery.bridge;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsExchange;
import com.sun.net.httpserver.HttpsParameters;
import com.sun.net.httpserver.HttpsServer;
import dev.igs.recovery.DeliveryWorker;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.net.ssl.SSLContext;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import javax.net.ssl.SSLPeerUnverifiedException;

/** Private direct bridge. Exact enrolled mTLS leaves, not request fields, select the realm. */
public final class PrivateBridge implements AutoCloseable {
    private static final Pattern ROUTE = Pattern.compile(
        "/v1/players/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})/deliver");
    private static final int HANDLERS = 4;
    private static final int QUEUED_EXCHANGES = 16;
    private record Scope(DeliveryWorker worker, Semaphore permits) {}
    private final Semaphore global = new Semaphore(2);
    private final HttpsServer server;
    private final ThreadPoolExecutor executor;

    public PrivateBridge(InetSocketAddress bind, SSLContext tls, Map<X509Certificate,DeliveryWorker> enrolled) throws IOException {
        Objects.requireNonNull(tls);
        Objects.requireNonNull(bind);
        if (!approvedBind(bind.getAddress())) {
            throw new IllegalArgumentException("An explicit local loopback or private IPv4 address is required");
        }
        var workers = Map.copyOf(enrolled);
        if (workers.isEmpty() || workers.size()>128) {
            throw new IllegalArgumentException("Explicit authenticated backend identities required");
        }
        Map<String,Semaphore> permits = new HashMap<>();
        Map<X509Certificate,Scope> identities = new HashMap<>();
        workers.forEach((leaf,worker) -> identities.put(leaf,new Scope(worker,
            permits.computeIfAbsent(worker.realm(),ignored -> new Semaphore(1)))));
        Map<X509Certificate,Scope> exact = Map.copyOf(identities);
        server = HttpsServer.create(bind,QUEUED_EXCHANGES);
        executor = new ThreadPoolExecutor(HANDLERS,HANDLERS,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(QUEUED_EXCHANGES),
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
        server.createContext("/", exchange -> handle(exchange,exact));
    }

    static InetAddress literal(String raw) throws IOException {
        if (raw==null || !raw.matches("(?:0|[1-9][0-9]{0,2})(?:\\.(?:0|[1-9][0-9]{0,2})){3}"))
            throw new IllegalArgumentException("Explicit canonical IPv4 required");
        String[] pieces = raw.split("\\.");
        byte[] bytes = new byte[4];
        for (int i=0;i<4;i++) {
            int value = Integer.parseInt(pieces[i]);
            if (value>255) throw new IllegalArgumentException("IPv4 octet out of range");
            bytes[i]=(byte)value;
        }
        InetAddress address=InetAddress.getByAddress(bytes);
        if (!approvedBind(address)) throw new IllegalArgumentException("Address is not assigned and allowed");
        return address;
    }

    private static boolean approvedBind(InetAddress address) throws IOException {
        if (!(address instanceof Inet4Address) || address.isAnyLocalAddress() || address.isMulticastAddress())
            return false;
        if (address.isLoopbackAddress()) return true;
        byte[] b = address.getAddress();
        int first=b[0]&255, second=b[1]&255;
        if (!(first==10 || first==172 && second>=16 && second<=31 || first==192 && second==168)) return false;
        NetworkInterface network=NetworkInterface.getByInetAddress(address);
        return network!=null && network.isUp();
    }

    private void handle(HttpExchange exchange, Map<X509Certificate,Scope> identities) throws IOException {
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
            Scope scope=identities.get(leaf);
            if (!scope.permits().tryAcquire()) {
                reply(exchange,503,"RETRY"); return;
            }
            try {
                if (!global.tryAcquire()) {
                    reply(exchange,503,"RETRY"); return;
                }
                DeliveryWorker.Result result;
                try {
                    result = scope.worker().deliverOne(UUID.fromString(path.group(1)),30);
                } catch (SQLException refused) {
                    // Do not serialize database details, tokens, or challenge/owner information.
                    result = DeliveryWorker.Result.RETRY;
                } finally {
                    global.release();
                }
                reply(exchange,switch(result) {
                    case EMPTY, DELIVERED -> 200;
                    case RETRY -> 503;
                    case CONFLICT -> 409;
                },result.name());
            } finally {
                scope.permits().release();
            }
        }
    }

    private static void reply(HttpExchange exchange,int status,String line) throws IOException {
        byte[] encoded = (line+"\n").getBytes(StandardCharsets.US_ASCII);
        exchange.getResponseHeaders().set("Content-Type","text/plain; charset=us-ascii");
        exchange.getResponseHeaders().set("Cache-Control","no-store");
        if (status==503) exchange.getResponseHeaders().set("Retry-After","2");
        exchange.sendResponseHeaders(status,encoded.length);
        exchange.getResponseBody().write(encoded);
    }

    public void start() { server.start(); }
    public int port() { return server.getAddress().getPort(); }
    @Override public void close() {
        try { server.stop(1); } finally { executor.shutdownNow(); }
    }
}
