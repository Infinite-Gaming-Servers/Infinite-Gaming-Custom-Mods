// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.UUID;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;

/** One bounded writer for exact stock noncombat activity. No attack observer, physical rewards, or local XP fallback. */
public final class MiningFabric implements DedicatedServerModInitializer {
    static final boolean ENABLED="1".equals(System.getenv("SKILLWORK_GATHERING_PREVIEW"));
    static final boolean MORE_ENABLED=ENABLED&&"1".equals(System.getenv("SKILLWORK_GATHERING_MORE_PREVIEW"));
    static final boolean HERBS_ENABLED=ENABLED&&"1".equals(System.getenv("SKILLWORK_HERBALISM_PREVIEW"));
    private static volatile Live live;
    private record Live(MinecraftServer server,AwardWorker worker){}

    @Override public void onInitializeServer(){
        ServerChunkEvents.CHUNK_GENERATE.register((l,c)->{
            if(ENABLED && l.method_14178().method_12129().getClass()==class_3754.class)
                ((FreshChunk)c).skillwork$generatedFromStockNoise();
        });
        ServerChunkEvents.CHUNK_UNLOAD.register((l,c)->((FreshChunk)c).skillwork$closeOrigin());
        ServerLifecycleEvents.SERVER_STARTED.register(server->{
            if(!ENABLED)return;
            if(live!=null)throw new IllegalStateException("Unexpected competing Skillwork server");
            var worker=new AwardWorker(()->{
                final XpStore store;
                try{
                    store=XpStore.open(setting("HOST"),Integer.parseInt(setting("PORT")),setting("SCHEMA"),
                        Path.of(setting("CA")),setting("USER"),setting("PASSWORD"),UUID.fromString(System.getenv("SKILLWORK_WORLD")));
                }catch(IllegalArgumentException|NullPointerException invalid){
                    throw new SQLException("Invalid server storage configuration","08001");
                }
                return new AwardWorker.Ledger(){
                    @Override public long revision() throws SQLException{return store.revision();}
                    @Override public XpStore.Result award(long prior,XpStore.Award a)throws SQLException{return store.award(prior,a);}
                    @Override public long balance(UUID p,XpStore.Skill s)throws SQLException{return store.balance(p,s);}
                    @Override public boolean availableDig(GigaDrill.Kind kind)throws SQLException{return store.availableDig(kind);}
                    @Override public GigaDrill.Result awardDirt(long rev,XpStore.Award a,GigaDrill.Request r)throws SQLException{return store.award(rev,a,r);}
                    @Override public boolean availableSmelting()throws SQLException{return store.availableSmelting();}
                    @Override public void registerCook(Smelting.At t,int roll)throws SQLException{store.registerCook(t,roll);}
                    @Override public Smelting.Claim claimCook(Smelting.At t)throws SQLException{return store.claimCook(t);}
                    @Override public boolean availableTaming()throws SQLException{return store.supportsSkill(7);}
                    @Override public boolean availableRepair()throws SQLException{return store.availableRepair();}
                    @Override public void registerRepair(UUID issue,UUID owner)throws SQLException{store.registerRepair(issue,owner);}
                    @Override public boolean repairIssued(UUID issue,UUID owner)throws SQLException{return store.repairIssued(issue,owner);}
                    @Override public void close()throws SQLException{store.close();}
                };
            },failure->System.err.println("Skillwork MariaDB writer unavailable; no XP fallback ("
                +(failure instanceof SQLException sql ? sql.getSQLState() : failure.getClass().getSimpleName())+")"),256);
            live=new Live(server,worker);
        });
        if(GigaDrill.ENABLED||GigaDrill.SUPER)ServerTickEvents.END_SERVER_TICK.register(GigaObservation::tick);
        if(GigaDrill.SUPER)ServerTickEvents.END_SERVER_TICK.register(SuperCoalObservation::tick);
        if(Archaeology.ENABLED)ServerTickEvents.END_SERVER_TICK.register(ArchaeologyObservation::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server->{
            if(Archaeology.ENABLED)ArchaeologyObservation.close(server);
            if(GigaDrill.ENABLED||GigaDrill.SUPER)GigaObservation.close(server);
            if(GigaDrill.SUPER)SuperCoalObservation.close(server);
            var old=live;
            if(old!=null&&old.server==server){
                live=null;
                old.worker.close();
            }
        });
        CommandRegistrationCallback.EVENT.register((commands,context,selection)->{
            var root=class_2170.method_9247("skillwork");
            root.then(class_2170.method_9247("mining").executes(ctx->profile(ctx.getSource(),XpStore.Skill.MINING)));
            if(FishingObservation.ENABLED)
                root.then(class_2170.method_9247("fishing").executes(ctx->profile(ctx.getSource(),XpStore.Skill.FISHING)));
            if(MORE_ENABLED){
                root.then(class_2170.method_9247("woodcutting").executes(ctx->profile(ctx.getSource(),XpStore.Skill.WOODCUTTING)));
            }
            if(MORE_ENABLED||Archaeology.ENABLED)root.then(class_2170.method_9247("excavation").executes(ctx->profile(ctx.getSource(),XpStore.Skill.EXCAVATION)));
            if(HERBS_ENABLED)
                root.then(class_2170.method_9247("herbalism").executes(ctx->profile(ctx.getSource(),XpStore.Skill.HERBALISM)));
            if(RepairObservation.ENABLED)
                root.then(class_2170.method_9247("repair").executes(ctx->profile(ctx.getSource(),XpStore.Skill.REPAIR)));
            if(TamingObservation.ENABLED)
                root.then(class_2170.method_9247("taming").executes(ctx->profile(ctx.getSource(),XpStore.Skill.TAMING)));
            commands.register(root);
        });
    }
    static boolean ready(MinecraftServer s){
        var a=live;return a!=null&&a.server==s&&a.worker.isReady();
    }
    static boolean player(class_3218 world,class_3222 p){
        var server=world.method_8503();
        return ready(server)&&server.method_18854()&&p.getClass()==class_3222.class&&p.field_13987!=null
           &&p.method_51469()==world&&p.method_5805()&&server.method_3760().method_14602(p.method_5667())==p
           &&p.field_13974.method_14257()==class_1934.field_9215;
    }
    static UUID receipt(class_3218 world,class_2338 x){
        var dim=world.method_27983().method_29177().toString();
        return UUID.nameUUIDFromBytes(("skillwork:block:v1:"+dim+":"+x.method_10063()).getBytes(StandardCharsets.UTF_8));
    }
    static void awardGathering(class_3218 world,class_3222 actor,class_2338 pos,XpStore.Skill skill,int xp){
        var a=live;
        if(a!=null&&a.server==world.method_8503()&&player(world,actor))
            a.worker.submit(new XpStore.Award(receipt(world,pos),actor.method_5667(),skill,xp),(x,result)->{});
    }
    static void awardFishing(class_3218 world,class_3222 p,UUID event,int amount){
        var a=live;
        if(FishingObservation.ENABLED&&a!=null&&a.server==world.method_8503()&&player(world,p))
            a.worker.submit(new XpStore.Award(event,p.method_5667(),XpStore.Skill.FISHING,amount),(x,result)->{});
    }
    static AwardWorker smelting(MinecraftServer s){
        var current=live;
        return current!=null&&current.server==s&&current.worker.smeltingReady()?current.worker:null;
    }
    static AwardWorker repair(MinecraftServer s){
        var current=live;
        return current!=null&&current.server==s&&current.worker.repairReady()?current.worker:null;
    }
    static boolean taming(MinecraftServer server){
        var state=live;return state!=null&&state.server==server&&state.worker.tamingReady();
    }
    static void awardTaming(class_3218 w,class_3222 p,UUID id,int xp){
        var state=live;
        if(TamingObservation.ENABLED&&state!=null&&state.server==w.method_8503()&&state.worker.tamingReady()&&player(w,p))
            state.worker.submit(new XpStore.Award(id,p.method_5667(),XpStore.Skill.TAMING,xp),(job,result)->{});
    }
    static boolean gigaReady(MinecraftServer server){
        var state=live;return state!=null&&state.server==server&&state.worker.gigaReady();
    }
    static boolean digReady(MinecraftServer server,GigaDrill.Kind kind){
        var state=live;return state!=null&&state.server==server&&state.worker.digReady(kind);
    }
    static void awardSuper(class_3218 w,class_3222 p,class_2818 c,class_2338 x,class_1799 pick,class_1542 item){
        var a=live;
        if(a==null||a.server!=w.method_8503()||!player(w,p))return;
        if(!a.worker.digReady(GigaDrill.Kind.COAL)){awardGathering(w,p,x,XpStore.Skill.MINING,400);return;}
        SuperCoalObservation.accepted(a.worker,w,p,c,x,pick,item);
    }
    static void awardDirt(class_3218 w,class_3222 p,class_2818 chunk,class_2338 pos,class_1799 shovel){
        var state=live;
        if(Archaeology.ENABLED&&state!=null&&state.server==w.method_8503()&&player(w,p))
            ArchaeologyObservation.accepted(state.worker,w,p,chunk,pos,shovel);
    }
    private static int profile(class_2168 source,XpStore.Skill skill)throws com.mojang.brigadier.exceptions.CommandSyntaxException{
        var p=source.method_9207();var a=live;var owner=p.method_5667();var conn=p.field_13987;
        var label=switch(skill){
            case MINING->"mining";case FISHING->"fishing";
            case WOODCUTTING->"woodcutting";case EXCAVATION->"excavation";
            case HERBALISM->"herbalism";case REPAIR->"repair";case TAMING->"taming";
        };
        if(a!=null&&a.server==p.method_51469().method_8503()&&a.server.method_18854()
          &&p.getClass()==class_3222.class&&a.server.method_3760().method_14602(owner)==p&&conn!=null
          &&(skill!=XpStore.Skill.TAMING||a.worker.tamingReady())&&(skill!=XpStore.Skill.REPAIR||a.worker.repairReady())
          &&a.worker.balance(owner,skill,xp->a.server.execute(()->{
            if(live==a&&a.worker.isReady()&&p.field_13987==conn&&a.server.method_3760().method_14602(owner)==p)
                p.method_43496(class_2561.method_43470("Skillwork "+label+" XP: "+xp));
          })))return 1;
        source.method_9213(class_2561.method_43470("Skillwork "+label+" XP is unavailable."));
        return 0;
    }
    private static String setting(String key){return System.getenv("SKILLWORK_MARIADB_"+key);}
}
