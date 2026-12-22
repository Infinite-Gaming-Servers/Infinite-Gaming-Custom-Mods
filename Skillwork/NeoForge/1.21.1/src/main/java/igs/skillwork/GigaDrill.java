// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Pinned default Retro Giga Drill arithmetic, independent of Minecraft state. */
final class GigaDrill {
    static final boolean ENABLED=DirtTreasures.ENABLED&&"1".equals(System.getenv("SKILLWORK_GIGA_DIRT_PREVIEW"));
    static final int WIN_TICKS=80, COOLDOWN_MS=240_000, BASE=40, BOOSTED=120;
    static final int MIN_LEVEL=minimum(System.getenv("SKILLWORK_GIGA_MIN_LEVEL"));
    static int minimum(String setting){
        if(setting==null||setting.isBlank())return 50;
        try{int n=Integer.parseInt(setting);return n>=50&&n<=1000?n:Integer.MAX_VALUE;}
        catch(NumberFormatException invalid){return Integer.MAX_VALUE;}
    }
    static int seconds(int level){return 2+Math.min(level,1000)/50;}
    record Request(UUID epoch, boolean start, long expiresNano){
        boolean live(){return System.nanoTime()-expiresNano<0;}
    }
    record Grant(UUID epoch, boolean start, int millis){
        static final Grant NONE=new Grant(null,false,0);
        long deadline(long now){return now+TimeUnit.MILLISECONDS.toNanos(millis);}
    }
    record Result(XpStore.Result state,Grant grant){}
    private GigaDrill(){}
}
