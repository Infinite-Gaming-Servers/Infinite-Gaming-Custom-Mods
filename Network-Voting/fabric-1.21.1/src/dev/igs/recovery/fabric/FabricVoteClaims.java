package dev.igs.recovery.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.igs.recovery.bridge.BackendClient.Result;
import dev.igs.recovery.bridge.BackendClient;
import java.io.*;
import java.net.URI;
import java.net.InetSocketAddress;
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
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_2168;
import net.minecraft.class_2561;
import net.minecraft.class_3222;
import net.minecraft.class_3244;
import net.minecraft.class_3176;
import net.minecraft.server.MinecraftServer;

/** Fabric 1.21.1 intermediary entry: uses the authenticated server-side player identity only. */
public final class FabricVoteClaims implements DedicatedServerModInitializer {
    private static final Logger LOG = Logger.getLogger("IGS.VoteClaims");
    private static final Set<String> PROXY_MODS=Set.of("fabricproxy","fabricproxy-lite","fabricproxy_lite","fabric-proxy-lite","velocity","bungeecord");
    private volatile Session session;
    private static final class Session {
        final MinecraftServer server;
        final BackendClient client;
        final ThreadPoolExecutor worker;
        final ClaimBook<class_3222,class_3244> book=new ClaimBook<>();
        long tick;
        Session(MinecraftServer server,BackendClient client,ThreadPoolExecutor worker) {
            this.server=server;this.client=client;this.worker=worker;
        }
    }

    @Override public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(this::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(this::stop);
        ServerTickEvents.END_SERVER_TICK.register(this::endTick);
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server) -> onJoin(server,handler));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> onDisconnect(server,handler));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer,newPlayer,alive) -> onReplacement(oldPlayer,newPlayer));
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment) ->
            dispatcher.register(LiteralArgumentBuilder.<class_2168>literal("claimvotekey").executes(context -> {
                var source=context.getSource();
                var player=source.method_44023();
                return player!=null&&source.method_36321(player)==source&&command(source.method_9211(),player) ? 1 : 0;
            })));
    }

    private static boolean directOnline(MinecraftServer server) {
        return server!=null&&server.getClass()==class_3176.class&&server.method_3816()
            &&server.method_3828()&&!server.method_3750()
            &&PROXY_MODS.stream().noneMatch(FabricLoader.getInstance()::isModLoaded);
    }

    private void start(MinecraftServer server) {
        if (!directOnline(server)) {
            LOG.info("Vote claims refused: a direct online-mode dedicated server is required.");
            return;
        }
        Path path=FabricLoader.getInstance().getConfigDir().resolve("igs-vote-claims.properties");
        if (!Files.exists(path,LinkOption.NOFOLLOW_LINKS)) {
            LOG.info("Vote claims disabled: no private configuration.");
            return;
        }
        try {
            var c=readClient(path);
            var pool=new ThreadPoolExecutor(2,2,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(16),work -> {
                var thread = new Thread(work,"igs-vote-claims");
                thread.setDaemon(true);
                return thread;
            },new ThreadPoolExecutor.AbortPolicy());
            session=new Session(server,c,pool);
            LOG.info("Vote claims ready for authenticated direct Fabric sessions.");
        } catch (Exception e) {
            LOG.warning("Vote claims disabled: invalid private configuration or TLS material.");
        }
    }

    private Session owned(MinecraftServer server){
        var s=session;
        return s!=null&&s.server==server&&server.method_18854()?s:null;
    }

    private void stop(MinecraftServer server) {
        var s=owned(server);
        if(s!=null){
            session=null;
            s.book.clear();
            s.worker.shutdownNow();
        }
    }

    private void onJoin(MinecraftServer server,class_3244 h){
        var s=owned(server);var p=h.method_32311();
        if(s!=null&&signedTransport(server,p,h))
            s.book.join(p.method_5667(),p,h,s.tick);
    }

    private void onReplacement(class_3222 old,class_3222 replacement){
        var server=replacement.field_13995;var s=owned(server);
        var h=replacement.field_13987;
        // Fabric PlayerManager fires AFTER_RESPAWN before its play listener replaces its player pointer.
        // Prior admitted owner and the same encrypted native connection, not a transient pointer, stage it.
        if(s==null||old.field_13995!=server)return;
        UUID id=old.method_5667();
        if(s.book.current(id,old,old.field_13987)==null)return;
        if(h==old.field_13987&&id.equals(replacement.method_5667())&&signedTransport(server,replacement,h)){
            s.book.respawn(id,old,replacement,h,s.tick);
        }else{
            s.book.disconnect(id,old.field_13987);
        }
    }

    private void onDisconnect(MinecraftServer server,class_3244 h){
        var p=h.method_32311();
        if(p==null)return;
        var owner=p.method_5667();
        Runnable mark=()->{
            var s=owned(server);
            if(s!=null)s.book.disconnect(owner,h);
        };
        if(server.method_18854())mark.run();else server.execute(mark);
    }

    private void endTick(MinecraftServer server){
        var s=owned(server);
        if(s==null)return;
        for(var p:s.book.due(++s.tick)){
            var token=s.book.accept(p,live(server,p.player(),p.handler()),s.tick);
            if(token!=null)submit(s,token,false);
        }
        for(int budget=2;budget>0;budget--){
            var token=s.book.poll(s.tick);
            if(token==null)break;
            if(live(server,token.player,token.handler))submit(s,token,false);
            else s.book.disconnect(token.owner,token.handler);
        }
    }

    private boolean command(MinecraftServer server,class_3222 player){
        if(player==null)return false;
        var s=owned(server);var handler=player.field_13987;
        var token=s==null?null:s.book.current(player.method_5667(),player,handler);
        if(token==null||!live(server,player,handler))return false;
        return submit(s,token,true);
    }

    static boolean live(MinecraftServer server,class_3222 player,class_3244 handler) {
        return signedTransport(server,player,handler)&&handler.method_32311()==player
            &&server.method_3760().method_14602(player.method_5667())==player
            &&server.method_3760().method_14571().contains(player);
    }

    private static boolean signedTransport(MinecraftServer server,class_3222 player,class_3244 handler){
        if(player==null||handler==null||server==null||!server.method_18854()||!directOnline(server)
                ||player.field_13995!=server||player.field_13987!=handler||player.method_14239())return false;
        var p=player.method_7334();
        if(p==null||!player.method_5667().equals(p.getId())||p.getId().version()!=4||p.getId().variant()!=2)return false;
        var io=server.method_3787();
        if(io==null||io.method_14351()!=server||!(handler.method_48107() instanceof InetSocketAddress remote)||remote.isUnresolved())
            return false;
        var connected=io.method_37909();
        synchronized(connected){
            int matching=0;
            for(var network:connected){
                if(network.method_10744()==handler&&network.method_10758()&&!network.method_10756()&&network.method_10771()
                      &&remote.equals(network.method_10755()))matching++;
            }
            return matching==1;
        }
    }

    private boolean submit(Session s,ClaimBook.Token<class_3222,class_3244> token,boolean requested){
        if(!s.book.begin(token,s.tick,requested)){
            if(requested)reply(token.player,"Please wait before checking vote keys again.");
            return false;
        }
        try{
            s.worker.execute(()->{
                Result result;
                try{
                    if(session!=s||!token.present())return;
                    result=s.client.deliver(token.owner);
                }catch(InterruptedException interrupted){
                    Thread.currentThread().interrupt();
                    result=Result.RETRY;
                }catch(IOException | RuntimeException unavailable){result=Result.RETRY;}
                var seen=result;
                s.server.execute(()->{
                    if(session!=s||s.book.current(token.owner,token.player,token.handler)!=token)return;
                    if(!live(s.server,token.player,token.handler)){
                        s.book.disconnect(token.owner,token.handler);
                        return;
                    }
                    s.book.completed(token,s.tick,seen==Result.RETRY,seen==Result.DELIVERED||seen==Result.CONFLICT);
                    switch(seen){
                        case DELIVERED -> reply(token.player,"Your vote key was added to this server's Crates balance.");
                        case EMPTY -> {if(requested)reply(token.player,"No vote key is waiting on this server.");}
                        case CONFLICT, RETRY -> {if(requested)reply(token.player,"Vote key delivery could not be confirmed. Try again later.");}
                    }
                });
            });
            return true;
        }catch(RejectedExecutionException busy){
            s.book.completed(token,s.tick,true,false);
            if(requested)reply(token.player,"Vote key service busy. Try again later.");
            return false;
        }
    }

    private static void reply(class_3222 player,String text) {
        player.method_7353(class_2561.method_43470(text),false); // sendMessage(Text.literal(...), false)
    }

    static BackendClient readClient(Path path) throws Exception {
        checkedPrivateFile(path);
        var p=new Properties(){
            private static final long serialVersionUID=1L;
            @Override public synchronized Object put(Object key,Object value){
                if(containsKey(key))throw new IllegalArgumentException("Duplicate private config key");
                return super.put(key,value);
            }
        };
        if(Files.size(path)>8192)throw new IOException("Private client config is too large");
        try (var reader=Files.newBufferedReader(path)) { p.load(reader); }
        if (!p.stringPropertyNames().equals(Set.of("bridge.origin","tls.keystore","tls.truststore"))) {
            throw new IOException("Invalid private client config");
        }
        // Separate environment injection leaves passwords out of both config and source.
        char[] keyPassword=env("IGS_VOTE_KEYSTORE_PASSWORD");
        char[] trustPassword=null;
        try {
            trustPassword=env("IGS_VOTE_TRUSTSTORE_PASSWORD");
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
            if(trustPassword!=null)Arrays.fill(trustPassword,'\0');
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
