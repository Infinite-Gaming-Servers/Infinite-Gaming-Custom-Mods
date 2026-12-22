package dev.igs.recovery;

import java.util.UUID;

/** Fixture-only bridge to byte-identical delegated SQL source. Not part of the inert observer artifact. */
public final class FixtureOracle {
    private FixtureOracle(){}
    public static SlotReservationProof.Quote quote(UUID owner,UUID attempt,UUID lease,int slot,String base){
        return new SlotReservationProof.Quote(owner,attempt,"isolated-slot-realm","isolated-slot-epoch-01",1,null,slot,
            "gold","normal","minecraft:gold_ingot",2,base,lease);
    }
    public static String binding(SlotReservationProof.Quote q){return q.binding();}
}
