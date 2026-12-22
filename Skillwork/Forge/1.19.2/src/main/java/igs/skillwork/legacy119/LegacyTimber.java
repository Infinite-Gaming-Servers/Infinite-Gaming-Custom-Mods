// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.api.distmarker.Dist;
@Mod("skillwork")
public final class LegacyTimber {
    private record Session(MinecraftServer server,CommittedRead reader,ThreadPoolExecutor thread){}
    private volatile Session live;
    public LegacyTimber(){
        if(FMLEnvironment.dist!=Dist.DEDICATED_SERVER)return;
        var bus=MinecraftForge.EVENT_BUS;bus.addListener(this::commands);bus.addListener(this::start);bus.addListener(this::stop);bus.addListener(this::unload);
    }
    private static String env(String key){return System.getenv("SKILLWORK_MARIADB_"+key);}
    private void start(ServerStartedEvent e){
        if(!"1".equals(System.getenv("SKILLWORK_FORGE119_READONLY"))||live!=null)return;
        try{
            var r=new CommittedRead(env("HOST"),Integer.parseInt(env("PORT")),env("SCHEMA"),env("USER"),env("PASSWORD"),Path.of(env("CA")),UUID.fromString(System.getenv("SKILLWORK_WORLD")));
            var pool=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(16),job->{var t=new Thread(job,"Skillwork read-only profiles");t.setDaemon(true);return t;});
            live=new Session(e.getServer(),r,pool);
        }catch(RuntimeException ex){org.slf4j.LoggerFactory.getLogger(LegacyTimber.class).warn("Read-only MariaDB settings incomplete; no local fallback");}
    }
    private void stop(ServerStoppingEvent e){var s=live;if(s!=null&&s.server()==e.getServer()){live=null;s.thread().shutdownNow();}}
    private void unload(ChunkEvent.Unload e){if(NativeGeneration.ENABLED&&e.getChunk() instanceof LevelChunk c)((NativeSites)c).skillwork$sites().close();}
    private boolean profile(ServerPlayer p){
        var s=live;if(s==null||p.getClass()!=ServerPlayer.class||p.getServer()!=s.server()||!s.server().isSameThread())return false;
        var id=p.getUUID();var socket=p.connection;var w=p.getLevel();if(socket==null||s.server().getPlayerList().getPlayer(id)!=p)return false;
        try{
            s.thread().execute(()->{
                String result;
                try{result="Skillwork woodcutting XP: "+s.reader().woodcutting(id);}
                catch(Exception e){result="Skillwork: committed MariaDB balance unavailable";}
                String text=result;
                s.server().execute(()->{if(live==s&&s.server().getPlayerList().getPlayer(id)==p&&p.connection==socket&&p.getLevel()==w)p.sendSystemMessage(Component.literal(text));});
            });return true;
        }catch(RejectedExecutionException full){return false;}
    }
    private void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("skillwork")
            .then(Commands.literal("status").executes(c->{c.getSource().sendSuccess(Component.literal("Skillwork 1.19.2: XP awards disabled; timber observation "+(NativeGeneration.ENABLED?"enabled":"disabled")+"; MariaDB reads "+(live==null?"disabled":"configured")),false);return 1;}))
            .then(Commands.literal("woodcutting").executes(c->{if(profile(c.getSource().getPlayerOrException()))return 1;c.getSource().sendFailure(Component.literal("Skillwork: read-only ledger unavailable or busy"));return 0;}))
            .then(Commands.literal("origin").requires(s->s.hasPermission(2)).then(Commands.argument("position",BlockPosArgument.blockPos()).executes(c->{
                var p=c.getSource().getPlayerOrException();var w=p.getLevel();var pos=BlockPosArgument.getLoadedBlockPos(c,"position");
                if(!NativeGeneration.ENABLED||p.getEyePosition().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos))>9.0){c.getSource().sendFailure(Component.literal("Origin unavailable: observer disabled or out of reach"));return 0;}
                var chunk=w.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
                var type=chunk==null?null:((NativeSites)chunk).skillwork$sites().inspect(pos.asLong());
                boolean exact=type!=null&&chunk.getBlockState(pos)==(type==SiteEvidence.Species.OAK?Blocks.OAK_LOG:Blocks.BIRCH_LOG).defaultBlockState();
                c.getSource().sendSuccess(Component.literal(exact?"Observed native "+type.name().toLowerCase(java.util.Locale.ROOT)+" trunk; no XP awarded":"No matching in-memory origin witness"),false);return exact?1:0;
            }))));
    }
}
