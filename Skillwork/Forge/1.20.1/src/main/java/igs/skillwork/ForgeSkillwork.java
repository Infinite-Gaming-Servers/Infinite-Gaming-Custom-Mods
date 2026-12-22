// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.*;
import net.minecraftforge.event.level.*;
import net.minecraftforge.event.server.*;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.LoggerFactory;

@Mod("skillwork")
public final class ForgeSkillwork {
    static final boolean OPT_IN="1".equals(System.getenv("SKILLWORK_FORGE_TIMBER_PREVIEW"));
    static final boolean MINING="1".equals(System.getenv("SKILLWORK_FORGE_MINING_PREVIEW"));
    private record Live(MinecraftServer server,AwardWorker worker){}
    private static volatile Live live;

    public ForgeSkillwork(){
        if(net.minecraftforge.fml.loading.FMLEnvironment.dist!=net.minecraftforge.api.distmarker.Dist.DEDICATED_SERVER)return;
        var bus=MinecraftForge.EVENT_BUS;
        bus.addListener(this::started);bus.addListener(this::stopping);bus.addListener(this::commands);
        bus.addListener(this::chunk);bus.addListener(this::unload);
        bus.addListener(EventPriority.HIGHEST,ForgeTimber::breakEvent);
        bus.addListener(this::tick);
    }
    private void chunk(ChunkEvent.Load e){
        // 47.4.23 supplies the generation bit; the 43.x Load constructor is NOT equivalent.
        if(trackingConfigured() && e.getLevel() instanceof ServerLevel w && e.getChunk() instanceof LevelChunk c)
            ((ForgeTimberChunk)c).skillwork$siteTrust().loaded(e.isNewChunk(),
                    w.getChunkSource().getGenerator().getClass()==NoiseBasedChunkGenerator.class);
    }
    private void unload(ChunkEvent.Unload e){
        if(trackingConfigured() && e.getChunk() instanceof LevelChunk c)((ForgeTimberChunk)c).skillwork$siteTrust().close();
    }
    private void tick(TickEvent.ServerTickEvent e){
        if(e.phase==TickEvent.Phase.END&&e.getServer().isSameThread())ForgeTimber.endTick();
    }
    static boolean ready(ServerLevel level){
        var l=live;return l!=null&&l.server()==level.getServer()&&l.worker().isReady();
    }
    public static boolean trackingConfigured(){return OPT_IN||MINING;}
    static boolean observing(){return live!=null;}
    static void offer(ServerLevel level,ServerPlayer p,BlockPos pos,net.minecraft.world.level.block.state.BlockState material){
        var l=live;
        if(l==null||!ready(level)||!ForgeTimber.player(level,p)||!ForgeTimber.enabledFor(material))return;
        var dimension=level.dimension().location().toString();var ore=ForgeOres.row(material);
        var award=ore!=null?ForgeTimberCredit.ore(dimension,pos.asLong(),p.getUUID(),ore):
                ForgeTimberCredit.award(dimension,pos.asLong(),p.getUUID(),material.is(net.minecraft.world.level.block.Blocks.OAK_LOG)?70:90);
        l.worker().submit(award,(job,result)->{});
    }
    private static String setting(String key){return Objects.toString(System.getenv("SKILLWORK_MARIADB_"+key),"");}
    private void started(ServerStartedEvent e){
        if(!trackingConfigured()||!e.getServer().isDedicatedServer()||live!=null)return;
        var server=e.getServer();
        var worker=new AwardWorker(()->{
            var s=XpStore.open(setting("HOST"),Integer.parseInt(setting("PORT")),setting("SCHEMA"),Path.of(setting("CA")),
                    setting("USER"),setting("PASSWORD"),UUID.fromString(System.getenv("SKILLWORK_WORLD")));
            return new AwardWorker.Ledger(){
                public long revision()throws SQLException{return s.revision();}
                public XpStore.Result award(long rev,XpStore.Award a)throws SQLException{return s.award(rev,a);}
                public long balance(UUID p,XpStore.Skill k)throws SQLException{return s.balance(p,k);}
                public Map<XpStore.Skill,Long> balances(UUID p)throws SQLException{return s.balances(p);}
                public void close()throws SQLException{s.close();}
            };
        },failure->LoggerFactory.getLogger(ForgeSkillwork.class).warn("Skillwork gathering writer unavailable or fenced; no local XP fallback"),256);
        live=new Live(server,worker);
    }
    private void stopping(ServerStoppingEvent e){
        var l=live;if(l!=null&&l.server()==e.getServer()){live=null;ForgeTimber.endTick();l.worker().close();}
    }
    private void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("skillwork")
            .then(Commands.literal("status").executes(c->{
                var l=live;boolean ok=l!=null&&l.server()==c.getSource().getServer()&&l.worker().isReady();
                c.getSource().sendSuccess(()->Component.literal(ok?"Skillwork gathering: MariaDB ready":"Skillwork gathering: disabled or unavailable"),false);
                return ok?1:0;
            }))
            .then(Commands.literal("woodcutting").executes(c->profile(c.getSource(),XpStore.Skill.WOODCUTTING,"woodcutting",OPT_IN)))
            .then(Commands.literal("mining").executes(c->profile(c.getSource(),XpStore.Skill.MINING,"mining",MINING))));
    }
    private int profile(net.minecraft.commands.CommandSourceStack source,XpStore.Skill skill,String name,boolean enabled)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
                var p=source.getPlayerOrException();var w=p.serverLevel();var l=live;var socket=p.connection;var id=p.getUUID();
                if(!enabled||l==null||!ready(w)||p.getClass()!=ServerPlayer.class||l.server().getPlayerList().getPlayer(id)!=p||socket==null
                        ||!l.worker().balance(id,skill,xp->l.server().execute(()->{
                    if(live==l&&l.worker().isReady()&&l.server().getPlayerList().getPlayer(id)==p&&p.connection==socket&&p.serverLevel()==w)
                        p.sendSystemMessage(Component.literal("Skillwork "+name+" XP: "+xp));
                }))){source.sendFailure(Component.literal("Skillwork MariaDB unavailable or busy"));return 0;}
                return 1;
    }
}
