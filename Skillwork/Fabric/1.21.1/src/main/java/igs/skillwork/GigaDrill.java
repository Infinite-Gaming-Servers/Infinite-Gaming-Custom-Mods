// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Pinned default standard Giga Drill arithmetic, independent of Minecraft state. */
final class GigaDrill {
    static final boolean ENABLED=Archaeology.ENABLED&&"1".equals(System.getenv("SKILLWORK_GIGA_DIRT_PREVIEW"));
    static final boolean SUPER=MiningFabric.ENABLED&&"1".equals(System.getenv("SKILLWORK_SUPER_COAL_PREVIEW"));
    enum Kind {
        DIRT("skillwork_giga_dirt",XpStore.Skill.EXCAVATION,40,120,"Giga Drill Breaker"),
        COAL("skillwork_super_coal",XpStore.Skill.MINING,400,400,"Super Breaker");
        final String table,label;
        final XpStore.Skill skill;
        final int base,boosted;
        Kind(String table,XpStore.Skill skill,int base,int boosted,String label){
            this.table=table;this.skill=skill;this.base=base;this.boosted=boosted;this.label=label;
        }
        boolean enabled(){return this==DIRT?ENABLED:SUPER;}
        boolean plain(net.minecraft.class_1799 t){return this==DIRT?MiningObservation.plainDirtTool(t):MiningObservation.plainCoalTool(t);}
        boolean target(net.minecraft.class_2680 s){return this==DIRT?MiningObservation.nativeDirt(s):MiningObservation.nativeCoal(s);}
    }
    static final int WIN_TICKS=80, COOLDOWN_MS=240_000, MIN_LEVEL=5, BASE=40, BOOSTED=120;
    static int seconds(int level){return 2+Math.min(level,100)/5;}
    record Request(Kind kind,UUID epoch, boolean start, long expiresNano){
        boolean live(){return System.nanoTime()-expiresNano<0;}
    }
    record Grant(Kind kind,UUID epoch, boolean start, int millis){
        static final Grant NONE=new Grant(null,null,false,0);
        long deadline(long now){return now+TimeUnit.MILLISECONDS.toNanos(millis);}
    }
    record Result(XpStore.Result state,Grant grant){}
    private GigaDrill(){}
}
