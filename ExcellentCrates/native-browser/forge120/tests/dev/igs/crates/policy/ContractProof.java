package dev.igs.crates.policy;

import java.time.Instant;
import java.util.*;
import static dev.igs.crates.policy.OpeningTiming.*;

public final class ContractProof {
    private static void ck(String s,boolean okay){if(!okay)throw new AssertionError(s);System.out.println("PASS K "+s);}
    record Display(String group,double weights){}
    private static boolean invalid(Runnable r){try{r.run();return false;}catch(IllegalArgumentException expected){return true;}}
    public static void main(String... args){
        var seq=new Fixed(3,60);var t=10_000L;var at=seq.finish(EMPTY,t);
        ck("exact shared fixed first completion opens a 60-second period",at.equals(new Window(70_000,1)));
        ck("exact equality holds prior cap, first later instant resets",at.at(70_000).equals(at)&&at.at(70_001).equals(EMPTY));
        ck("shared permanent period preserves nonexpiring sentinel and streak",new Fixed(3,-1).finish(new Window(-1,1),t).equals(new Window(-1,2)));
        var daily=new Daily("America/New_York");var t1=Instant.parse("2026-03-08T05:00:00Z").toEpochMilli();
        ck("shared verified daily date uses exact DST midnight and strict expiry",daily.next(t1)-t1==23*3_600_000L&&daily.held(daily.next(t1),daily.next(t1))&&!daily.held(daily.next(t1),daily.next(t1)+1));
        var rows=List.of(new Display("same",1),new Display("same",3),new Display("different",10));
        var views=ConfiguredWeights.baseOdds(rows,Display::group,Display::weights,Map.of("same",3d,"different",1d,"unused",90d));
        ck("configured display uses same distinct-rarity partition as protected weighted proof without producing a random draw",
            ConfiguredWeights.distinctRarities(rows,Display::group).equals(List.of("same","different"))&&views.equals(List.of(.1875,.5625,.25)));
        ck("no missing rarity, infinite weight, or zero eligible configured values produce displayed odds",
            invalid(()->ConfiguredWeights.baseOdds(rows,Display::group,Display::weights,Map.of("same",3d)))
            &&invalid(()->ConfiguredWeights.baseOdds(rows,Display::group,Display::weights,Map.of("same",3d,"different",Double.POSITIVE_INFINITY)))
            &&invalid(()->ConfiguredWeights.baseOdds(rows,Display::group,r->0,Map.of("same",3d,"different",1d))));
        var aa="1".repeat(64);var bb="2".repeat(64);var cc="3".repeat(64);var pair=new CustodyFacts.NativePair(bb,aa);
        ck("shared exact custody fact needs distinct immutable stock generations",invalid(()->new CustodyFacts.NativePair(aa,aa))
            &&invalid(()->new CustodyFacts.NativePair("spoof",aa))&&CustodyFacts.samePredecessor(aa,pair));
        ck("exact shared stock ancestry rejects backward and detached pair combinations",
            CustodyFacts.extendsExact(pair,new CustodyFacts.NativePair(cc,bb))&&!CustodyFacts.extendsExact(pair,new CustodyFacts.NativePair(aa,bb))
            &&!CustodyFacts.extendsExact(pair,new CustodyFacts.NativePair(cc,aa)));
        ck("verified native data alone is neither permitted session nor MariaDB authority",CustodyFacts.missingLiveAuthority().size()==3);
    }
}
