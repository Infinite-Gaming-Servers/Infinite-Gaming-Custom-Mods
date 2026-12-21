package dev.igs.recovery.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.igs.recovery.bridge.BackendClient.Result;
import dev.igs.recovery.bridge.BackendClient;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;
import javax.net.ssl.*;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_2168;
import net.minecraft.class_2561;
import net.minecraft.class_3222;
import net.minecraft.server.MinecraftServer;

/** Fabric 1.21.1 intermediary entry: uses the authenticated server-side player identity only. */
public final class FabricVoteClaims implements DedicatedServerModInitializer {
    private static final Logger LOG = Logger.getLogger("IGS.VoteClaims");
    private final Set<UUID> running = ConcurrentHashMap.newKeySet();
    private volatile Session session;
    private record Session(MinecraftServer server,BackendClient client,ThreadPoolExecutor worker) {}

    @Override public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(this::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(this::stop);
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server) -> queue(server,handler.method_32311(),false));
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment) ->
            dispatcher.register(LiteralArgumentBuilder.<class_2168>literal("claimvotekey").executes(context -> {
                var source = context.getSource();
                return queue(source.method_9211(),source.method_9207(),true) ? 1 : 0;
            })));
    }

    private void start(MinecraftServer server) {
        // isOnlineMode — do not accept offline or inferred proxy identity.
        if (!server.method_3828()) {
            LOG.info("Vote claims refused: this server does not verify player authentication.");
            return;
        }
        Path path=FabricLoader.getInstance().getConfigDir().resolve("igs-vote-claims.properties");
        if (!Files.exists(path,LinkOption.NOFOLLOW_LINKS)) {
            LOG.info("Vote claims disabled: no private configuration.");
            return;
        }
        try {
            var c=readClient(path);
            var pool=new ThreadPoolExecutor(1,2,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32),work -> {
                var thread = new Thread(work,"igs-vote-claims");
                thread.setDaemon(true);
                return thread;
            },new ThreadPoolExecutor.AbortPolicy());
            session=new Session(server,c,pool);
            LOG.info("Vote claims ready for authenticated Fabric player connections.");
        } catch (Exception e) {
            LOG.warning("Vote claims disabled: invalid private configuration or TLS material.");
        }
    }

    private void stop(MinecraftServer server) {
        var s=session;
        if (s!=null && s.server()==server) {
            session=null;
            s.worker().shutdownNow();
            running.clear();
        }
    }

    private boolean queue(MinecraftServer server,class_3222 player,boolean requested) {
        Session s=session;
        UUID id=player.method_5667();  // Entity#getUuid — never parsed from command input or another identity.
        var connection=player.field_13987;
        if (s==null || s.server()!=server || !server.method_3828() ||
                server.method_3760().method_14602(id)!=player || connection==null) {
            if (requested) reply(player,"Vote claims are not available on this connection.");
            return false;
        }
        if (!running.add(id)) {
            if (requested) reply(player,"A vote claim is already being checked.");
            return false;
        }
        try {
            s.worker().execute(() -> {
                Result result;
                try {
                    if (session!=s) return;
                    result=s.client().deliver(id);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (IOException e) {
                    result=Result.RETRY;
                } finally {
                    running.remove(id);
                }
                var finalResult=result;
                server.execute(() -> {
                    // Suppress stale callbacks to another session or changed player connection.
                    if (session!=s || server.method_3760().method_14602(id)!=player || player.field_13987!=connection) return;
                    switch (finalResult) {
                        case DELIVERED -> reply(player,"Your vote key was added to this server's Crates balance.");
                        case EMPTY -> { if (requested) reply(player,"No vote key is waiting on this server."); }
                        case CONFLICT, RETRY -> { if (requested) reply(player,"Vote key delivery could not be confirmed. Try again later."); }
                    }
                });
            });
            return true;
        } catch (RejectedExecutionException e) {
            running.remove(id);
            if (requested) reply(player,"Vote key service busy. Try again later.");
            return false;
        }
    }

    private static void reply(class_3222 player,String text) {
        player.method_7353(class_2561.method_43470(text),false); // sendMessage(Text.literal(...), false)
    }

    private static BackendClient readClient(Path path) throws Exception {
        checkedPrivateFile(path);
        var p=new Properties();
        try (var reader=Files.newBufferedReader(path)) { p.load(reader); }
        if (!p.stringPropertyNames().equals(Set.of("bridge.origin","tls.keystore","tls.truststore"))) {
            throw new IOException("Invalid private client config");
        }
        // Separate environment injection leaves passwords out of both config and source.
        char[] keyPassword=env("IGS_VOTE_KEYSTORE_PASSWORD");
        char[] trustPassword=env("IGS_VOTE_TRUSTSTORE_PASSWORD");
        try {
            KeyStore keys=loadPrivate(Path.of(p.getProperty("tls.keystore")),keyPassword);
            KeyStore trusted=loadPrivate(Path.of(p.getProperty("tls.truststore")),trustPassword);
            var km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            km.init(keys,keyPassword);
            var tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tm.init(trusted);
            var context=SSLContext.getInstance("TLS");
            context.init(km.getKeyManagers(),tm.getTrustManagers(),null);
            return new BackendClient(URI.create(p.getProperty("bridge.origin")),context);
        } finally {
            Arrays.fill(keyPassword,'\0');
            Arrays.fill(trustPassword,'\0');
        }
    }

    private static char[] env(String key) throws IOException {
        String p=System.getenv(key);
        if (p==null || p.isEmpty()) throw new IOException("Required keystore password was not supplied");
        return p.toCharArray();
    }

    private static KeyStore loadPrivate(Path p,char[] pass) throws Exception {
        checkedPrivateFile(p);
        var ks = KeyStore.getInstance("PKCS12");
        try (var in=Files.newInputStream(p)) { ks.load(in,pass); }
        return ks;
    }

    private static void checkedPrivateFile(Path path) throws IOException {
        Path p=path.toAbsolutePath().normalize();
        Path parent=p.getParent();
        if (parent==null || !parent.toRealPath().equals(parent) ||
                !Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS) || Files.size(p)>4194304) {
            throw new IOException("Private regular file required");
        }
        var f=Files.getPosixFilePermissions(p,LinkOption.NOFOLLOW_LINKS);
        var d=Files.getPosixFilePermissions(parent);
        if (!f.contains(PosixFilePermission.OWNER_READ)
                || !Set.of(PosixFilePermission.OWNER_READ,PosixFilePermission.OWNER_WRITE).containsAll(f)
                || d.contains(PosixFilePermission.GROUP_WRITE) || d.contains(PosixFilePermission.OTHERS_WRITE)) {
            throw new IOException("Private owner-only path required");
        }
    }
}
