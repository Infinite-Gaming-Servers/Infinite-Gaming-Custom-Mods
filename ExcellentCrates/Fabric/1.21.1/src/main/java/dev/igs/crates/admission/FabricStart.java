package dev.igs.crates.admission;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import dev.igs.crates.policy.ProtectedSaveVerification;
import net.minecraft.class_155;
import net.minecraft.class_3176;
import net.minecraft.class_3222;
import net.minecraft.class_5218;
import net.minecraft.server.MinecraftServer;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Registers lifecycle diagnostics only. Does not expose commands, surgery on login, or inventory hooks. */
public final class FabricStart {
    private FabricStart(){}
    public static void recordStartup(MinecraftServer s){
        var settings=StartSettings.read(FabricLoader.getInstance().getConfigDir().resolve("igs-crates.start"));
        var inspection=ProtectedSaveVerification.unavailable(); // no ambient runtime provider or credentials lookup.
        var gate=StartGate.hold(settings,observe(s,null),inspection);
        var log=System.getLogger("IGS Crates");
        log.log(System.Logger.Level.INFO,"Protected-save opening route inactive: "+gate);
        log.log(System.Logger.Level.INFO,"Ledger play commands: " +
            ("enabled".equals(System.getenv("IGS_CRATES_PLAY")) ? "enabled" : "disabled"));
        log.log(System.Logger.Level.INFO,"Protected save verification: "+inspection);
    }
    // This is read-only browser authorization, not login provenance sufficient to trust an opening transaction.
    public static boolean currentDisplayViewer(MinecraftServer s,class_3222 p){
        if(s==null||p==null)return false;
        return exactTarget()&&dedicatedOnline(s)&&s.method_18854()&&currentRegistry(s,p)&&p.field_13987.method_48106();
    }
    private static boolean exactTarget(){
        var loader=FabricLoader.getInstance().getModContainer("fabricloader");
        var version=class_155.method_16673();
        var target=ProtectedSaveVerification.TARGET;
        return version!=null&&target.game().equals(version.method_48019())&&version.method_37912().method_38494()==target.saveVersion()
            &&loader.map(m->target.loaderVersion().equals(m.getMetadata().getVersion().getFriendlyString())).orElse(false)
            &&FabricLoader.getInstance().getModContainer("fabric-api")
                .map(m->target.apiVersion().equals(m.getMetadata().getVersion().getFriendlyString())).orElse(false);
    }
    private static boolean dedicatedOnline(MinecraftServer s){
        return s!=null&&s.getClass()==class_3176.class&&s.method_3816()&&s.method_3828();
    }
    private static boolean currentRegistry(MinecraftServer s,class_3222 p){
        if(p==null||p.getClass()!=class_3222.class||p.method_51469().method_8503()!=s
            ||s.method_3847(p.method_51469().method_27983())!=p.method_51469())return false;
        var players=s.method_3760();UUID owner=p.method_5667();
        return players!=null&&players.method_14561()==s&&players.method_14602(owner)==p
            &&oneExact(players.method_14571().stream().filter(x->owner.equals(x.method_5667())).toList(),p)
            &&oneExact(p.method_51469().method_18766(x->owner.equals(x.method_5667())),p)
            &&p.field_13987!=null&&p.field_13987.field_14140==p;
    }
    static StartGate.Observed observe(MinecraftServer s,class_3222 p){
        boolean thread=s!=null&&s.method_18854();
        return new StartGate.Observed(exactTarget(),dedicatedOnline(s),thread,
            thread&&directory(s.method_27050(class_5218.field_24188),s.method_27050(class_5218.field_24182)),thread&&currentRegistry(s,p));
    }
    private static boolean oneExact(java.util.List<class_3222> actors,class_3222 expected){
        return actors.size()==1&&actors.getFirst()==expected;
    }
    static java.util.Set<StartGate.Obstacle> check(MinecraftServer s,class_3222 p,StartSettings settings){
        return StartGate.hold(settings,observe(s,p));
    }
    static boolean directory(Path world,Path player){
        if(world==null||player==null)return false;
        try{
            Path w=world.toAbsolutePath().normalize(),d=player.toAbsolutePath().normalize();
            if(!d.equals(w.resolve("playerdata"))||!w.equals(w.toRealPath())||!d.equals(d.toRealPath()))return false;
            var a=Files.readAttributes(d,BasicFileAttributes.class,NOFOLLOW_LINKS);
            return a.isDirectory()&&!a.isSymbolicLink()&&a.fileKey()!=null;
        }catch(IOException|RuntimeException denied){return false;}
    }
}
