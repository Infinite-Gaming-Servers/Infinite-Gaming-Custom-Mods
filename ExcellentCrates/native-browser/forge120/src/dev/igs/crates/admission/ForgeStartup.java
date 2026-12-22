package dev.igs.crates.admission;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import dev.igs.crates.LaunchGuard;
import dev.igs.crates.policy.ProtectedSaveVerification;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Read-only stock registry diagnostics. A connected viewer is not authenticated opening provenance. */
public final class ForgeStartup {
    private ForgeStartup(){}
    public static void recordStartup(MinecraftServer s){
        var settings=StartSettings.read(FMLPaths.CONFIGDIR.get().resolve("igs-crates.start"));
        var inspection=ProtectedSaveVerification.unavailable();
        var gate=StartGate.hold(settings,observe(s,null),inspection);
        var log=System.getLogger("IGS Crates");
        log.log(System.Logger.Level.INFO,"Protected-save opening route inactive: "+gate);
        log.log(System.Logger.Level.INFO,"Ledger play commands: " +
            ("enabled".equals(System.getenv("IGS_CRATES_PLAY")) ? "enabled" : "disabled"));
        log.log(System.Logger.Level.INFO,"Protected save verification: "+inspection);
    }
    public static boolean currentDisplayViewer(MinecraftServer s,ServerPlayer p){
        return s!=null&&p!=null&&exactTarget()&&dedicatedOnline(s)&&s.isSameThread()
            &&currentRegistry(s,p)&&p.connection.isAcceptingMessages();
    }
    private static boolean exactTarget(){
        var nativeVersion=SharedConstants.getCurrentVersion();
        var target=ProtectedSaveVerification.TARGET;
        return nativeVersion!=null&&target.game().equals(nativeVersion.getName())
            &&nativeVersion.getDataVersion().getVersion()==target.saveVersion()
            &&LaunchGuard.exact(FMLLoader.versionInfo(),Runtime.version().feature());
    }
    static boolean dedicatedOnline(MinecraftServer s){
        return s!=null&&s.getClass()==DedicatedServer.class&&s.isDedicatedServer()&&s.usesAuthentication();
    }
    private static boolean currentRegistry(MinecraftServer s,ServerPlayer p){
        if(p==null||p.getClass()!=ServerPlayer.class||p.getServer()!=s||p.serverLevel().getServer()!=s
            ||s.getLevel(p.serverLevel().dimension())!=p.serverLevel())return false;
        var players=s.getPlayerList();var owner=p.getUUID();
        return players!=null&&players.getServer()==s&&players.getPlayer(owner)==p
            &&oneExact(players.getPlayers().stream().filter(x->owner.equals(x.getUUID())).toList(),p)
            &&oneExact(p.serverLevel().getPlayers(x->owner.equals(x.getUUID())),p)
            &&p.connection!=null&&p.connection.player==p;
    }
    private static boolean oneExact(List<ServerPlayer> actors,ServerPlayer expected){return actors.size()==1&&actors.get(0)==expected;}
    static StartGate.Observed observe(MinecraftServer s,ServerPlayer p){
        boolean thread=s!=null&&s.isSameThread();
        return new StartGate.Observed(exactTarget(),dedicatedOnline(s),thread,
            thread&&directory(s.getWorldPath(LevelResource.ROOT),s.getWorldPath(LevelResource.PLAYER_DATA_DIR)),thread&&currentRegistry(s,p));
    }
    static boolean directory(Path world,Path player){
        if(world==null||player==null)return false;
        try{
            var w=world.toAbsolutePath().normalize();var d=player.toAbsolutePath().normalize();
            if(!d.equals(w.resolve("playerdata"))||!w.equals(w.toRealPath())||!d.equals(d.toRealPath()))return false;
            var meta=Files.readAttributes(d,BasicFileAttributes.class,NOFOLLOW_LINKS);
            return meta.isDirectory()&&!meta.isSymbolicLink()&&meta.fileKey()!=null;
        }catch(IOException|RuntimeException denied){return false;}
    }
}
