package dev.igs.recovery;

import dev.igs.recovery.bridge.BackendClient;
import dev.igs.recovery.bridge.PrivateBridge;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Map;
import java.util.UUID;
import javax.net.ssl.*;

public final class BridgeChecks {
    private static final UUID PLAYER=UUID.fromString("c74d521e-0d08-450c-a07b-061e5f2463b1");
    private static int passed;
    public static void main(String[] args) throws Exception {
        String endpoint="localhost:"+args[0]+"/";
        Path material=Path.of(args[1]);
        char[] password=System.getenv("FIX_TLS_PASS").toCharArray();
        var database = Maria.verifiedTls(endpoint+"keys_prod","fixture_keys",System.getenv("FIX_KEYS"),args[2]);
        var voteDb = Maria.verifiedTls(endpoint+"votes_prod","fixture_votes",System.getenv("FIX_VOTES"),args[2]);
        var secondDb = Maria.verifiedTls(endpoint+"keys_shadow","fixture_shadow",System.getenv("FIX_SHADOW"),args[2]);
        var ledger = new VoteLedger(voteDb,"igs");
        var primary = new DeliveryWorker(ledger,new CrateStore(database,"target"),"target");
        var second = new DeliveryWorker(ledger,new CrateStore(secondDb,"shadow"),"shadow");
        long before=LiveChecks.number(database,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance");
        var serverTls=context(material,"server",password);
        var allowedTls=context(material,"allowed",password);
        var secondTls=context(material,"second",password);
        var unknownTls=context(material,"unknown",password);
        var noClientTls=context(material,null,password);
        var trust=Map.of(certificate(material.resolve("allowed.pem")),primary,certificate(material.resolve("second.pem")),second);
        try (var bridge = new PrivateBridge(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0),serverTls,trust)) {
            bridge.start();
            URI origin=URI.create("https://localhost:"+bridge.port());
            URI nativePath=origin.resolve("/v1/players/"+PLAYER+"/deliver");
            var target = new BackendClient(origin,allowedTls);
            var shadow = new BackendClient(origin,secondTls);
            ledger.enqueue("site","BridgePlayer",12345,PLAYER,"target","normal",2);
            check("plaintext client origin refused before connecting",argumentRefused(() -> new BackendClient(URI.create("http://localhost:"+bridge.port()),allowedTls)));
            check("client without certificate cannot request rewards",ioRefused(() -> new BackendClient(origin,noClientTls).deliver(PLAYER)));
            check("unregistered same-subject valid certificate cannot request rewards",ioRefused(() -> new BackendClient(origin,unknownTls).deliver(PLAYER)));
            check("hostname mismatch TLS denied",ioRefused(() -> new BackendClient(URI.create("https://127.0.0.1:"+bridge.port()),allowedTls).deliver(PLAYER)));
            check("cross-world registered certificate cannot deliver target vote",shadow.deliver(PLAYER)==DeliveryWorker.Result.EMPTY
              && LiveChecks.number(secondDb,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance")==0);
            var raw=HttpClient.newBuilder().sslContext(allowedTls).build();
            check("non-POST method denied",status(raw,HttpRequest.newBuilder(nativePath).GET().build())==405);
            check("caller cannot supply world override",status(raw,HttpRequest.newBuilder(URI.create(nativePath+"?world=shadow")).POST(HttpRequest.BodyPublishers.noBody()).build())==404);
            check("unexpected request body denied",status(raw,HttpRequest.newBuilder(nativePath).POST(HttpRequest.BodyPublishers.ofString("body")).build())==400);
            check("rejected calls left target balance unchanged",LiveChecks.number(database,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance")==before);
            check("enrolled leaf grants only its world",target.deliver(PLAYER)==DeliveryWorker.Result.DELIVERED
              && LiveChecks.number(database,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance")==before+2);
            check("request replay does not grant again",target.deliver(PLAYER)==DeliveryWorker.Result.EMPTY
              && LiveChecks.number(database,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance")==before+2);
            ledger.enqueue("site","BridgePlayer",12445,PLAYER,"shadow","normal",3);
            check("second leaf can deliver its distinct destination",shadow.deliver(PLAYER)==DeliveryWorker.Result.DELIVERED
              && target.deliver(PLAYER)==DeliveryWorker.Result.EMPTY
              && LiveChecks.number(secondDb,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance")==3);
        }
        System.out.println(passed+" live mTLS bridge checks passed");
    }
    private static int status(HttpClient c,HttpRequest r) throws Exception {
        return c.send(r,HttpResponse.BodyHandlers.discarding()).statusCode();
    }
    private static SSLContext context(Path data,String leaf,char[] pass) throws Exception {
        var ts=KeyStore.getInstance("PKCS12");
        ts.load(null,null);
        ts.setCertificateEntry("fixture-ca",certificate(data.resolve("ca.pem")));
        var trust=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(ts);
        KeyManager[] managers=new KeyManager[0];
        if (leaf!=null) {
            var ks=KeyStore.getInstance("PKCS12");
            try (var in=Files.newInputStream(data.resolve(leaf+".p12"))) { ks.load(in,pass); }
            var factory=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(ks,pass);
            managers=factory.getKeyManagers();
        }
        var ctx=SSLContext.getInstance("TLS");
        ctx.init(managers,trust.getTrustManagers(),null);
        return ctx;
    }
    private static X509Certificate certificate(Path path) throws Exception {
        try (var in=Files.newInputStream(path)) {
            return (X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
    }
    @FunctionalInterface private interface Step { void run() throws Exception; }
    private static boolean ioRefused(Step s) throws Exception {
        try { s.run(); return false; } catch (IOException expected) { return true; }
    }
    private static boolean argumentRefused(Step s) throws Exception {
        try { s.run(); return false; } catch (IllegalArgumentException expected) { return true; }
    }
    private static void check(String label,boolean ok) {
        if (!ok) throw new AssertionError(label);
        System.out.println("PASS B"+(++passed)+" "+label);
    }
}
