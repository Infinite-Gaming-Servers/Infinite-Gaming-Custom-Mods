// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;

/** Server-thread-only witnesses. Durable SQL is authoritative; live preparations are never recovered. */
public final class GigaObservation {
    private static final int CAPACITY=256;
    private static final Map<UUID,Grip> grips=new HashMap<>();
    private record Grip(class_3218 world,class_3222 player,Object connection,class_1799 shovel,int slot,
                        UUID epoch,GigaDrill.Kind kind,long readyUntil,long activeUntil,long activeTick){
        boolean owner(class_3218 w,class_3222 p,class_1799 t){
            return w==world&&player==p&&connection==p.field_13987&&shovel==t&&p.method_6047()==t
                &&p.method_31548().field_7545==slot&&p.method_5687(2)&&MiningFabric.player(w,p)&&kind.plain(t);
        }
        boolean active(){return activeUntil!=0&&System.nanoTime()-activeUntil<0&&world.method_8503().method_3780()<activeTick;}
        boolean ready(){return activeUntil==0&&world.method_8503().method_3780()<readyUntil;}
    }
    public static void ready(class_3218 w,class_3222 p,class_1799 tool,class_1268 hand,class_1269 nativeResult){
        if((!GigaDrill.ENABLED&&!GigaDrill.SUPER)||hand!=class_1268.field_5808||nativeResult!=class_1269.field_5811
          ||!MiningFabric.player(w,p)||!p.method_5687(2)||p.method_6047()!=tool||!p.method_6079().method_7960())return;
        GigaDrill.Kind kind=null;
        for(var option:GigaDrill.Kind.values())
            if(option.enabled()&&MiningFabric.digReady(w.method_8503(),option)&&option.plain(tool)){kind=option;break;}
        if(kind==null)return;
        var id=p.method_5667();var old=grips.get(id);
        if(old!=null&&old.active()&&old.player==p&&old.world==w&&old.connection==p.field_13987)return;
        if(old!=null&&(old.ready()||old.activeUntil==-1&&w.method_8503().method_3780()<old.readyUntil)&&old.owner(w,p,tool))return;
        if(grips.size()>=CAPACITY&&!grips.containsKey(id))return;
        grips.put(id,new Grip(w,p,p.field_13987,tool,p.method_31548().field_7545,UUID.randomUUID(),kind,
            (long)w.method_8503().method_3780()+GigaDrill.WIN_TICKS,0,0));
        p.method_43496(class_2561.method_43470(kind==GigaDrill.Kind.DIRT?"Skillwork: shovel raised.":"Skillwork: pickaxe raised."));
    }
    static GigaDrill.Request accepted(class_3218 w,class_3222 p,class_1799 tool,GigaDrill.Kind kind){
        if(!kind.enabled()||!MiningFabric.digReady(w.method_8503(),kind)||tool.method_7919()>=249)return null;
        var id=p.method_5667();var grip=grips.get(id);
        if(grip==null||grip.kind!=kind||!grip.owner(w,p,tool))return null;
        if(grip.active())return new GigaDrill.Request(kind,grip.epoch,false,grip.activeUntil);
        if(!grip.ready())return null;
        // The first positively accepted harvest consumes the ephemeral raise. Keep this exact
        // witness alive only long enough for its SQL result; it cannot restart until retired.
        grips.put(id,new Grip(w,p,grip.connection,tool,grip.slot,grip.epoch,kind,
            (long)w.method_8503().method_3780()+GigaDrill.WIN_TICKS,-1,0));
        return new GigaDrill.Request(kind,grip.epoch,true,System.nanoTime()+TimeUnit.SECONDS.toNanos(2));
    }
    static void refused(class_3218 w,class_3222 p,GigaDrill.Request request){
        if(request==null||!request.start()||!w.method_8503().method_18854())return;
        var slot=grips.get(p.method_5667());
        if(slot!=null&&slot.world==w&&slot.player==p&&slot.epoch.equals(request.epoch())&&slot.activeUntil==-1)
            grips.remove(p.method_5667(),slot);
    }
    static boolean effect(class_3218 w,class_3222 p,class_1799 shovel,GigaDrill.Grant grant,long requestStarted){
        var id=p.method_5667();var grip=grips.get(id);
        if(grip==null||!grant.epoch().equals(grip.epoch)||!grip.owner(w,p,shovel)
          ||shovel.method_7919()>=249||grant.kind()!=grip.kind||!MiningFabric.digReady(w.method_8503(),grip.kind))return false;
        if(grant.start()){
            var until=grant.deadline(requestStarted);
            if(grip.activeUntil!=-1||w.method_8503().method_3780()>=grip.readyUntil||System.nanoTime()-until>=0)return false;
            var active=new Grip(w,p,grip.connection,shovel,grip.slot,grip.epoch,grip.kind,0,until,
                (long)w.method_8503().method_3780()+grant.millis()/50);
            grips.put(id,active);
            p.method_43496(class_2561.method_43470("Skillwork: "+grip.kind.label+" active."));
        }else if(!grip.active())return false;
        var wear=shovel.method_7919();
        shovel.method_7970(1,p,class_1304.field_6173);
        return p.method_6047()==shovel&&shovel.method_7919()==wear+1;
    }
    public static float speed(class_3218 w,class_3222 p,class_2680 s,class_2338 x,float normal){
        if((!GigaDrill.ENABLED&&!GigaDrill.SUPER)||(normal!=.4f&&normal!=6f/3f/30f))return normal;
        var grip=grips.get(p.method_5667());
        // Vanilla plain stock shovel, grounded/default speed only; no equipment potion, tooltip or enchantment mutation.
        if(grip==null||!grip.active()||!grip.owner(w,p,p.method_6047())||!grip.kind.target(s)
          ||!MiningFabric.digReady(w.method_8503(),grip.kind)||normal!=(grip.kind==GigaDrill.Kind.DIRT?.4f:6f/3f/30f)
          ||!w.method_8505(p,x)||!p.method_56093(x,1d))return normal;
        var chunk=MiningObservation.loadedChunk(w,x);
        return chunk!=null&&chunk.method_8320(x)==s&&((FreshChunk)chunk).skillwork$eligible(x.method_10063())
            ?(6f+26f)/(grip.kind==GigaDrill.Kind.DIRT?.5f:3f)/30f:normal;
    }
    static void tick(MinecraftServer server){
        if(!grips.isEmpty())grips.entrySet().removeIf(e->{
            var g=e.getValue();return g.world.method_8503()==server
                &&(!g.owner(g.world,g.player,g.shovel)||(!g.ready()&&!g.active()
                &&(g.activeUntil!=-1||server.method_3780()>=g.readyUntil)));
        });
    }
    static void close(MinecraftServer server){grips.entrySet().removeIf(e->e.getValue().world.method_8503()==server);}
    private GigaObservation(){}
}
