// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;

/** An opt-in native Super Breaker only on newly generated, accepted plain Coal Ore. */
public final class SuperCoalObservation {
    private static final int MAX_WAITING=256;
    private static final GigaDrill.Kind MODE=GigaDrill.Kind.COAL;
    private static final ConcurrentHashMap<Site,Pending> waiting=new ConcurrentHashMap<>();
    private record Site(class_2818 chunk,long pos){}
    private record Pending(MinecraftServer server,long deadline){}
    public static void wrote(class_2818 c,class_2338 x){
        if(GigaDrill.SUPER&&!waiting.isEmpty())waiting.remove(new Site(c,x.method_10063()));
    }
    static void tick(MinecraftServer server){
        if(!waiting.isEmpty())waiting.entrySet().removeIf(e->e.getValue().server==server&&e.getValue().deadline<server.method_3780());
    }
    static void close(MinecraftServer server){waiting.entrySet().removeIf(e->e.getValue().server==server);}
    static void accepted(AwardWorker writer,class_3218 w,class_3222 player,class_2818 chunk,class_2338 pos,class_1799 pick,class_1542 drop){
        var srv=w.method_8503();var x=pos.method_10062();var conn=player.field_13987;
        var base=new XpStore.Award(MiningFabric.receipt(w,x),player.method_5667(),MODE.skill,MODE.base);
        if(waiting.size()>=MAX_WAITING||!player.method_5687(2)){
            writer.submit(base,(job,result)->{});return;
        }
        var site=new Site(chunk,x.method_10063());
        var proof=new Pending(srv,(long)srv.method_3780()+100);
        if(waiting.putIfAbsent(site,proof)!=null)return;
        var request=GigaObservation.accepted(w,player,pick,MODE);
        if(request==null){waiting.remove(site,proof);writer.submit(base,(job,result)->{});return;}
        long queued=System.nanoTime();
        boolean ok=writer.submitArchaeology(base,request,(xp,outcome,grant)->{
            if(outcome!=XpStore.Outcome.APPLIED||grant.epoch()==null){
                waiting.remove(site,proof);
                if(request.start())srv.execute(()->GigaObservation.refused(w,player,request));
                return;
            }
            boolean extra=rolled(xp);
            srv.execute(()->{
                try{
                    if(waiting.get(site)!=proof||srv!=proof.server||srv.method_3780()>proof.deadline
                        ||!MiningFabric.player(w,player)||player.field_13987!=conn||!player.method_5687(2)||!player.method_56093(x,1d)
                        ||MiningObservation.loadedChunk(w,x)!=chunk||!((FreshChunk)chunk).skillwork$eligible(site.pos)
                        ||!w.method_8320(x).method_26215()||!drop.method_24515().equals(x)||!ServerItemWitness.registered(w,drop)
                        ||!plainCoal(drop.method_6983()))return;
                    if(!GigaObservation.effect(w,player,pick,grant,queued)||!extra)return;
                    if(waiting.get(site)!=proof||!ServerItemWitness.registered(w,drop)||!plainCoal(drop.method_6983()))return;
                    var result=drop.method_6983().method_7972();
                    result.method_7939(3);
                    drop.method_6979(result);
                }finally{waiting.remove(site,proof);GigaObservation.refused(w,player,request);}
            });
        });
        if(!ok){waiting.remove(site,proof);GigaObservation.refused(w,player,request);}
    }
    // Pinned default double-drop probability increases linearly from level one to a guaranteed
    // result at level 100. Active Super upgrades this paid bonus from +1 to +2. Mother Lode
    // only unlocks at level 100, where active Super's fallback already guarantees the same +2.
    static int chance(long xp){return Archaeology.level(xp)*100;}
    static boolean qualifies(long xp,int draw){return draw>=0&&draw<10000&&draw<chance(xp);}
    private static boolean rolled(long xp){return qualifies(xp,roll());}
    private static int roll(){return ThreadLocalRandom.current().nextInt(10000);}
    private static boolean plainCoal(class_1799 s){
        var coal=class_7923.field_41178.method_10223(class_2960.method_60654("minecraft:coal"));
        return s.method_7947()==1&&class_1799.method_31577(s,new class_1799(coal));
    }
    private SuperCoalObservation(){}
}
