package dev.igs.recovery;

import dev.igs.crates.preview.ConfiguredOffer;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.*;
import java.util.function.DoubleSupplier;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.WeightedPolicy.*;

/** Qualification bridge: the only engine operation reachable here is plan. No reserve, debit, grant or acknowledgement. */
public final class NativeOfferPlanner {
    private final MixedCustodyProof backend;
    private NativeOfferPlanner(DataSource maria){backend=new MixedCustodyProof(maria,()->0);}
    /** Qualification lane only: exact local scope, verify-full TLS, no caller-supplied driver flags or alternate store. */
    public static NativeOfferPlanner verifiedLocal(int port,String account,String password,String caFile){
        if(port<1||port>65535||!"offer_writer".equals(account))throw new IllegalArgumentException("Requires scoped local plan writer");
        return new NativeOfferPlanner(Maria.verifiedTls("localhost:"+port+"/igs_slot_custody_qa",account,password,caFile));
    }
    public record Request(UUID owner,UUID attempt,UUID lease,int awardSlot,String primary,String otherSlots){}
    public enum Status {HELD_SAME_OFFER,HELD_OTHER_REVIEW}
    public record Terms(String offer,String reward,String rarity,String item,int quantity,int cap,int period,long chosenMillis){}
    public record Held(Status status,Optional<Terms> terms){
        public Held{Objects.requireNonNull(status);Objects.requireNonNull(terms);if((status==Status.HELD_SAME_OFFER)!=terms.isPresent())throw new IllegalArgumentException();}
    }
    private static Catalog convert(ConfiguredOffer.Basis offer){
        var tiers=new TreeMap<String,Tier>();var rewards=new ArrayList<Reward>();
        for(var o:offer.options()){
            var tier=new Tier(o.rarity(),o.rarityWeight());var previous=tiers.putIfAbsent(o.rarity(),tier);
            if(previous!=null&&!previous.equals(tier))throw new IllegalArgumentException("Inconsistent tier");
            rewards.add(new Reward(o.rarity(),o.id(),o.item(),o.quantity(),o.weight(),Set.of(),Set.of(),new Daily("-")));
        }
        return new Catalog(offer.digest(),new Fixed(offer.cap(),offer.period()),tiers,rewards);
    }
    /** Entirely separate from any native runtime route. Only the explicitly scoped existing legacy schema can be used. */
    public Optional<Held> planFirst(ConfiguredOffer.Basis offer,Request requested,DoubleSupplier draw)throws SQLException{
        Objects.requireNonNull(offer);Objects.requireNonNull(requested);Objects.requireNonNull(draw);
        // Existing custody schema's first-generation virtual lane has one installed crate/key scope.
        // Refuse any differently named crate or key *before* looking up an earlier attempt.
        if(!"gold".equals(offer.crate())||!"normal".equals(offer.key()))return Optional.empty();
        var draft=new Quote(requested.owner(),requested.attempt(),requested.lease(),Mode.FREE_VIRTUAL,1,null,null,
            requested.awardSlot(),0,requested.primary(),requested.otherSlots(),null);
        var planned=backend.plan(draft,convert(offer),draw::getAsDouble);
        if(planned.isEmpty())return Optional.empty();
        var p=planned.orElseThrow().pin();
        // Existing attempt belongs to different reviewed economics: no redraw, no stale price returned as current.
        if(!p.digest().equals(offer.digest()))return Optional.of(new Held(Status.HELD_OTHER_REVIEW,Optional.empty()));
        // Confirm actual terms against native parsed contents, not display icon, YAML order or DB text alone.
        var nativeOption=offer.options().stream().filter(o->o.id().equals(p.name())).findFirst().orElseThrow(()->new SQLException("Unknown held reward"));
        if(!nativeOption.rarity().equals(p.tier())||!nativeOption.item().equals(p.item())||nativeOption.quantity()!=p.quantity()
            ||p.kind().amount()!=offer.cap()||p.kind().seconds()!=offer.period()||p.daily().active()
            ||!p.before().equals(EMPTY)||p.previousDue()!=0)throw new SQLException("Held plan disagrees with validated native catalogue");
        return Optional.of(new Held(Status.HELD_SAME_OFFER,Optional.of(new Terms(p.digest(),p.name(),p.tier(),p.item(),p.quantity(),p.kind().amount(),p.kind().seconds(),p.chosen()))));
    }
}
