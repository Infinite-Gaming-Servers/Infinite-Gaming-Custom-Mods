// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;

/** Exact pinned vanilla-compatible Dirt treasure entries, Retro default mode. */
public final class Archaeology {
    public record Treasure(String id,int level,int chance10000,int xp){}
    public record Found(Treasure treasure,int orb){}
    private static final List<Treasure> DIRT=List.of(
        new Treasure("potato",100,300,50),
        new Treasure("spyglass",70,10,500),
        new Treasure("cake",750,5,3000),
        new Treasure("red_mushroom",500,50,80),
        new Treasure("brown_mushroom",500,50,80),
        new Treasure("glowstone_dust",50,500,80),
        new Treasure("music_disc_13",250,5,3000),
        new Treasure("music_disc_cat",250,5,3000),
        // music_disc_bounce is absent from the exact Minecraft 1.21.1 item registry.
        new Treasure("diamond",350,13,1000),
        new Treasure("cocoa_beans",350,133,100),
        new Treasure("quartz",850,50,100),
        new Treasure("name_tag",250,5,3000)
    );
    static int level(long cumulative){
        return GatheringProfile.meter(cumulative).level();
    }
    static int rank(int level){
        if(level>=1000)return 8;
        if(level>=850)return 7;
        if(level>=750)return 6;
        if(level>=650)return 5;
        if(level>=500)return 4;
        if(level>=350)return 3;
        if(level>=250)return 2;
        return level>=1?1:0;
    }
    static List<Treasure> dirt(){return DIRT;}
    public static List<Found> plan(long xp){return plan(xp,Archaeology::roll);}
    static List<Found> plan(long xp,IntSupplier draw){
        int l=level(xp),r=rank(l);var found=new ArrayList<Found>();
        for(Treasure t:DIRT){
            if(l<t.level)continue;
            int chance=draw.getAsInt();
            if(chance<0||chance>=10000)throw new IllegalArgumentException("untrusted treasure roll");
            if(chance>=t.chance10000)continue;
            int orb=draw.getAsInt();
            if(orb<0||orb>=10000)throw new IllegalArgumentException("untrusted orb roll");
            found.add(new Found(t,orb<r*200?r:0));
        }
        return List.copyOf(found);
    }
    private static int roll(){return ThreadLocalRandom.current().nextInt(10000);}
    private Archaeology(){}
}
