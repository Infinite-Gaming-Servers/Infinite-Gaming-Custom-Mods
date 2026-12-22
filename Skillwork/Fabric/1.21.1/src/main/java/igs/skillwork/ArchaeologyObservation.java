// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;

public final class ArchaeologyObservation {
    private static final ConcurrentHashMap<Site,Pending> waiting=new ConcurrentHashMap<>();
    private static final int MAX_WAITING=256;
    private record Site(class_2818 chunk,long pos){}
    private record Pending(MinecraftServer server,long deadline){}
    public static boolean enabled(){return Archaeology.ENABLED;}
    public static void wrote(class_2818 c,class_2338 at){
        if(enabled()&&!waiting.isEmpty())waiting.remove(new Site(c,at.method_10063()));
    }
    static void tick(MinecraftServer server){
        if(!waiting.isEmpty())waiting.entrySet().removeIf(e->e.getValue().server==server&&e.getValue().deadline<server.method_3780());
    }
    static void close(MinecraftServer server){
        waiting.entrySet().removeIf(e->e.getValue().server==server);
    }
    static void accepted(AwardWorker writer,class_3218 w,class_3222 player,class_2818 chunk,class_2338 pos,class_1799 shovel){
        var server=w.method_8503();var immutable=pos.method_10062();
        var base=new XpStore.Award(MiningFabric.receipt(w,immutable),player.method_5667(),XpStore.Skill.EXCAVATION,40);
        var conn=player.field_13987;
        if(!player.method_5687(2)||waiting.size()>=MAX_WAITING){
            writer.submit(base,(job,result)->{});return;
        }
        var site=new Site(chunk,immutable.method_10063());var record=new Pending(server,(long)server.method_3780()+100);
        if(waiting.putIfAbsent(site,record)!=null)return;
        long queuedAt=System.nanoTime();
        var request=GigaObservation.accepted(w,player,shovel,GigaDrill.Kind.DIRT);
        boolean queued=writer.submitArchaeology(base,request,(xp,result,grant)->{
            if(result==XpStore.Outcome.APPLIED){
                var first=Archaeology.plan(xp);
                var second=grant.epoch()==null?java.util.List.<Archaeology.Found>of():Archaeology.plan(xp);
                var third=grant.epoch()==null?java.util.List.<Archaeology.Found>of():Archaeology.plan(xp);
                server.execute(()->{
                    try{
                        if(!original(w,player,conn,site,record,immutable))return;
                        boolean boosted=grant.epoch()!=null;
                        if(boosted&&!GigaObservation.effect(w,player,shovel,grant,queuedAt))return;
                        if(!boosted)GigaObservation.refused(w,player,request);
                        var passes=boosted?java.util.List.of(first,second,third):java.util.List.of(first);
                        for(int roll=0;roll<passes.size();roll++)for(var found:passes.get(roll)){
                            if(!original(w,player,conn,site,record,immutable))return;
                            var treasure=found.treasure();
                            var key=class_2960.method_60654("minecraft:"+treasure.id());
                            var type=class_7923.field_41178.method_17966(key);
                            if(type.isEmpty())continue;
                            var item=new class_1542(w,immutable.method_10263()+.5,immutable.method_10264()+.5,immutable.method_10260()+.5,
                                new class_1799(type.get()));
                            if(!w.method_8649(item)||!ServerItemWitness.registered(w,item))continue;
                            if(!original(w,player,conn,site,record,immutable))return;
                            if(found.orb()>0)w.method_8649(new class_1303(w,immutable.method_10263()+.5,immutable.method_10264()+.5,immutable.method_10260()+.5,found.orb()));
                            var id="skillwork:dirt-treasure:v1:"+base.event()+":"+treasure.id()+(roll==0?"":":roll:"+roll);
                            var extra=UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.US_ASCII));
                            writer.submit(new XpStore.Award(extra,player.method_5667(),XpStore.Skill.EXCAVATION,treasure.xp()),(a,r)->{});
                        }
                    }finally{waiting.remove(site,record);GigaObservation.refused(w,player,request);}
                });
            }else{
                waiting.remove(site,record);
                if(request!=null&&request.start())server.execute(()->GigaObservation.refused(w,player,request));
            }
        });
        if(!queued){waiting.remove(site,record);GigaObservation.refused(w,player,request);}
    }
    private static boolean original(class_3218 w,class_3222 p,Object conn,Site site,Pending proof,class_2338 x){
        return waiting.get(site)==proof&&w.method_8503()==proof.server&&proof.deadline>=proof.server.method_3780()
            &&MiningFabric.player(w,p)&&p.field_13987==conn&&p.method_5687(2)&&p.method_56093(x,1d)
            &&MiningObservation.loadedChunk(w,x)==site.chunk&&((FreshChunk)site.chunk).skillwork$eligible(site.pos)
            &&w.method_8320(x).method_26215();
    }
    private ArchaeologyObservation(){}
}
