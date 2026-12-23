// SPDX-License-Identifier: GPL-3.0-only
import com.google.gson.JsonParser;
import com.vexsoftware.votifier.model.Vote;
import com.vexsoftware.votifier.support.forwarding.proxy.client.VoteRequest;
import com.vexsoftware.votifier.support.forwarding.proxy.client.VotifierProtocol2Encoder;
import dev.igs.recovery.*;
import dev.igs.recovery.bridge.*;
import dev.igs.recovery.gateway.GatewayMain;
import io.netty.buffer.ByteBuf;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import javax.net.ssl.*;

/** Disposable loopback fixture. Run once per loader with its candidate before gateway.jar on the class path. */
public final class LoopbackVoteCheck {
    private static KeyStore load(Path file) throws Exception {
        var store = KeyStore.getInstance("PKCS12");
        try (var stream = Files.newInputStream(file)) {
            store.load(stream, System.getenv("FIX_STORE").toCharArray());
        }
        return store;
    }

    private static SSLContext context(KeyStore identity, KeyStore trust) throws Exception {
        var km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(identity, System.getenv("FIX_STORE").toCharArray());
        var tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tm.init(trust);
        var tls = SSLContext.getInstance("TLS");
        tls.init(km.getKeyManagers(), tm.getTrustManagers(), null);
        return tls;
    }

    private static void submit(int port, Key key, Vote vote) throws Exception {
        try (var socket = new Socket("127.0.0.1",port)) {
            socket.setSoTimeout(10000);
            var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            String challenge = reader.readLine().split(" ")[2];
            var encoder = new EmbeddedChannel(new VotifierProtocol2Encoder(key));
            try {
                encoder.writeOutbound(new VoteRequest(challenge,vote));
                ByteBuf data = encoder.readOutbound();
                try { data.readBytes(socket.getOutputStream(),data.readableBytes()); }
                finally { data.release(); }
            } finally { encoder.finishAndReleaseAll(); }
            var response = JsonParser.parseString(reader.readLine()).getAsJsonObject();
            if (!"ok".equals(response.get("status").getAsString())) throw new AssertionError("V2 receipt failed");
        }
    }

    public static void main(String[] args) throws Exception {
        if (!LoopbackVoteCheck.class.desiredAssertionStatus()) throw new IllegalStateException("Use -ea");
        var candidate = Path.of(BackendClient.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (!Files.isSameFile(candidate,Path.of(args[2]))) throw new AssertionError("Wrong backend client");
        var lab = Path.of(args[1]);
        String ca = lab.resolve("ca.pem").toString();
        String db = "localhost:" + Integer.parseInt(args[0]) + "/";
        var ledger = new VoteLedger(Maria.verifiedTls(db+"votes_fixture","fixture_votes",System.getenv("FIX_VOTES"),ca),"igs");
        var realm = Maria.verifiedTls(db+"keys_fixture","fixture_keys",System.getenv("FIX_KEYS"),ca);
        var worker = new DeliveryWorker(ledger,new CrateStore(realm,"target"),"target");
        var owner = UUID.randomUUID();
        String username = "fixture"+owner.toString().substring(0,8);
        var p = new Properties();
        int port;
        try (var probe = new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) { port=probe.getLocalPort(); }
        p.setProperty("bind.host","127.0.0.1");
        p.setProperty("bind.port",Integer.toString(port));
        p.setProperty("reward.key","normal");
        p.setProperty("reward.amount","2");
        p.setProperty("provider.fixture",UUID.randomUUID().toString());
        p.setProperty("player."+username,owner+",target");
        p.setProperty("database.endpoint",db+"votes_fixture");
        p.setProperty("database.user","fixture_votes");
        p.setProperty("database.password",System.getenv("FIX_VOTES"));
        p.setProperty("database.ca",ca);
        p.setProperty("database.network","igs");
        var ctor = GatewayMain.class.getDeclaredConstructor(Properties.class);
        ctor.setAccessible(true);
        var bind = GatewayMain.class.getDeclaredMethod("bind");
        bind.setAccessible(true);
        var server = load(lab.resolve("server.p12"));
        var client = load(lab.resolve("client.p12"));
        var trusted = load(lab.resolve("trust.p12"));
        var leaf = (X509Certificate)client.getCertificate("client");
        try (var gateway = ctor.newInstance(p);
             var bridge = new PrivateBridge(new InetSocketAddress("127.0.0.1",0),
                    context(server,trusted),Map.of(leaf,worker))) {
            bind.invoke(gateway);
            bridge.start();
            var backend = new BackendClient(URI.create("https://localhost:"+bridge.port()),context(client,trusted));
            var vote = new Vote("fixture",username,"127.0.0.1",Long.toString(System.currentTimeMillis()));
            submit(port,gateway.getTokens().get("fixture"),vote);
            submit(port,gateway.getTokens().get("fixture"),vote);
            assert backend.deliver(UUID.randomUUID()) == BackendClient.Result.EMPTY;
            assert backend.deliver(owner) == BackendClient.Result.DELIVERED;
            assert backend.deliver(owner) == BackendClient.Result.EMPTY;
            try (var conn=realm.getConnection();
                 var query=conn.prepareStatement("SELECT quantity FROM virtual_key_balance WHERE player=UNHEX(?) AND key_id=?")) {
                query.setString(1,owner.toString().replace("-",""));
                query.setString(2,"normal");
                try (var rows=query.executeQuery()) { assert rows.next() && rows.getInt(1)==2 && !rows.next(); }
            }
            System.out.println("PASS V2 replay, authenticated bridge and exact Crates balance " + candidate.getFileName());
        }
    }
}
