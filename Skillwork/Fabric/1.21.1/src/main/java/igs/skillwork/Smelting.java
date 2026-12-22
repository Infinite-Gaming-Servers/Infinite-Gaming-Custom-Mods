// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Scope: default child projection with Repair absent (zero) in this exact candidate. */
public final class Smelting {
    public static final boolean ENABLED=MiningFabric.ENABLED&&"1".equals(System.getenv("SKILLWORK_SMELTING_PREVIEW"));
    public record Ticket(UUID event, UUID owner){}
    public record At(Ticket ticket,String dimension,long site) {
        public byte[] dimensionAscii(){return dimension.getBytes(StandardCharsets.US_ASCII);}
    }
    public record Claim(boolean granted,int multiplier,boolean second) {
        static final Claim DENIED=new Claim(false,1,false);
    }
    static int boundedChild(long miningXp){return boundedLevel(miningXp)/2;}
    private static int boundedLevel(long xp){
        int lo=0,hi=200;
        while(lo<hi){
            int mid=(lo+hi+1)/2;
            if(10L*mid*mid+1010L*mid<=xp)lo=mid;else hi=mid-1;
        }
        return lo;
    }
    static int multiplier(int child){
        if(child>=85)return 5;
        if(child>=65)return 4;
        if(child>=35)return 3;
        if(child>=25)return 2;
        return 1;
    }
    static Claim grant(long miningXp,int roll){
        return grant(miningXp,0,roll);
    }
    static Claim grant(long miningXp,long repairXp,int roll){
        int child=(boundedLevel(miningXp)+boundedLevel(repairXp))/2;
        return new Claim(true,multiplier(child),roll<Math.min(child,100)*5);
    }
    private Smelting(){}
}
