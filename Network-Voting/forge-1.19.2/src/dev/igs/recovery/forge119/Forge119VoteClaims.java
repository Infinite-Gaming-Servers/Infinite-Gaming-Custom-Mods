package dev.igs.recovery.forge119;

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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.MinecraftServer;

/** Forge 1.19.2 private qualification candidate. Direct authenticated play sessions only. */
@Mod("igs_vote_claims_f119_qa")
public final class Forge119VoteClaims {
    private static final Logger LOG = Logger.getLogger("IGS.VoteClaims");
    private static final Set<String> PROXY_MODS=Set.of("proxycompatibleforge","proxy_compatible_forge","velocity","bungeecord","modernforwarding","forgevelocity","bungeeforge");
    private volatile Session session;
    private static final class Session {
        final MinecraftServer server;
        final BackendClient client;
        final ThreadPoolExecutor worker;
        final ClaimBook<ServerPlayer,ServerGamePacketListenerImpl> book=new ClaimBook<>();
        long tick;
        Session(MinecraftServer server,BackendClient client,ThreadPoolExecutor worker) {
            this.server=server;this.client=client;this.worker=worker;
        }
    }

    public Forge119VoteClaims() {
        if(FMLEnvironment.dist!=Dist.DEDICATED_SERVER)return;
        var bus=MinecraftForge.EVENT_BUS;
        bus.addListener(this::started);
        bus.addListener(this::stopping);
        bus.addListener(this::tick);
        bus.addListener(this::join);
        bus.addListener(this::logout);
        bus.addListener(this::replacement);
        bus.addListener(this::commands);
    }
    private void started(ServerStartedEvent e){start(e.getServer());}
    private void stopping(ServerStoppingEvent e){stop(e.getServer());}
    private void tick(TickEvent.ServerTickEvent e){
        if(e.phase==TickEvent.Phase.END)endTick(e.getServer());
    }
    private void join(PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer p)onJoin(p.getServer(),p.connection);
    }
    private void logout(PlayerEvent.PlayerLoggedOutEvent e){
        if(e.getEntity() instanceof ServerPlayer p)onDisconnect(p.getServer(),p,p.connection);
    }
    private void replacement(PlayerEvent.PlayerRespawnEvent e){
        if(e.getEntity() instanceof ServerPlayer p&&p.connection!=null&&p.connection.player!=null)
            onReplacement(p.connection.player,p);
    }
    private void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(LiteralArgumentBuilder.<CommandSourceStack>literal("claimvotekey").executes(context->{
            var source=context.getSource();
            return source.getEntity() instanceof ServerPlayer player&&source.withSource(player)==source&&command(source.getServer(),player)?1:0;
        }));
    }

    private static boolean directOnline(MinecraftServer server) {
        return server!=null&&server.getClass()==DedicatedServer.class&&server.isDedicatedServer()
            &&server.usesAuthentication()&&!server.isStopped()
            &&PROXY_MODS.stream().noneMatch(ModList.get()::isLoaded);
    }

    private void start(MinecraftServer server) {
        if (!directOnline(server)) {
            LOG.info("Vote claims refused: a direct online-mode dedicated server is required.");
            return;
        }
        Path path=FMLPaths.CONFIGDIR.get().resolve("igs-vote-claims.properties");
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
            LOG.info("Vote claims ready for authenticated direct Forge 1.19.2 sessions.");
        } catch (Exception e) {
            LOG.warning("Vote claims disabled: invalid private configuration or TLS material.");
        }
    }

    private Session owned(MinecraftServer server){
        var s=session;
        return s!=null&&s.server==server&&server.isSameThread()?s:null;
    }

    private void stop(MinecraftServer server) {
        var s=owned(server);
        if(s!=null){
            session=null;
            s.book.clear();
            s.worker.shutdownNow();
        }
    }

    private void onJoin(MinecraftServer server,ServerGamePacketListenerImpl h){
        if(server==null||h==null)return;
        var s=owned(server);var p=h.player;
        if(s!=null&&signedTransport(server,p,h))
            s.book.join(p.getUUID(),p,h,s.tick);
    }

    private void onReplacement(ServerPlayer old,ServerPlayer replacement){
        var server=replacement.getServer();var s=owned(server);
        var h=replacement.connection;
        // Patched Forge fires PlayerRespawnEvent before the stock packet listener writes its player field.
        // Prior admitted owner and the same encrypted native connection, not a transient pointer, stage it.
        if(s==null||old.getServer()!=server)return;
        UUID id=old.getUUID();
        if(s.book.current(id,old,old.connection)==null)return;
        if(h==old.connection&&id.equals(replacement.getUUID())&&signedTransport(server,replacement,h)){
            s.book.respawn(id,old,replacement,h,s.tick);
        }else{
            s.book.disconnect(id,old.connection);
        }
    }

    private void onDisconnect(MinecraftServer server,ServerPlayer p,ServerGamePacketListenerImpl h){
        if(server==null||p==null||h==null)return;
        var owner=p.getUUID();
        Runnable mark=()->{
            var s=owned(server);
            if(s!=null)s.book.disconnect(owner,h);
        };
        if(server.isSameThread())mark.run();else server.execute(mark);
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

    private boolean command(MinecraftServer server,ServerPlayer player){
        if(player==null)return false;
        var s=owned(server);var handler=player.connection;
        var token=s==null?null:s.book.current(player.getUUID(),player,handler);
        if(token==null||!live(server,player,handler))return false;
        return submit(s,token,true);
    }

    static boolean live(MinecraftServer server,ServerPlayer player,ServerGamePacketListenerImpl handler) {
        return signedTransport(server,player,handler)&&handler.player==player
            &&server.getPlayerList().getPlayer(player.getUUID())==player
            &&server.getPlayerList().getPlayers().contains(player);
    }

    private static boolean signedTransport(MinecraftServer server,ServerPlayer player,ServerGamePacketListenerImpl handler){
        if(player==null||handler==null||server==null||!server.isSameThread()||!directOnline(server)
                ||player.getServer()!=server||player.connection!=handler||player.hasDisconnected())return false;
        var p=player.getGameProfile();
        if(p==null||!player.getUUID().equals(p.getId())||p.getId().version()!=4||p.getId().variant()!=2)return false;
        var io=server.getConnection();
        if(io==null||io.getServer()!=server)return false;
        // Forge 1.19.2: bind to the exact listener identity in stock network IO without a private field,
        // request-supplied address, synthetic forwarding address or cast to mutable network internals.
        var connected=io.getConnections();
        synchronized(connected){
            int matches=0;
            for(var item:connected)if(verifiedChannel(item,handler))matches++;
            return matches==1;
        }
    }

    static boolean verifiedChannel(Connection c,ServerGamePacketListenerImpl h){
        return c!=null&&h!=null&&c.getPacketListener()==h&&c.isConnected()&&!c.isMemoryConnection()&&c.isEncrypted()
            &&c.getRemoteAddress() instanceof InetSocketAddress remote&&!remote.isUnresolved();
    }

    private boolean submit(Session s,ClaimBook.Token<ServerPlayer,ServerGamePacketListenerImpl> token,boolean requested){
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

    private static void reply(ServerPlayer player,String text) {
        player.sendSystemMessage(Component.literal(text));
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
