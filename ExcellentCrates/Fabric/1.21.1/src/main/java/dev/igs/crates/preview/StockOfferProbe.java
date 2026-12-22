package dev.igs.crates.preview;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import net.minecraft.*;

/** Read-only stock projection. Does not return any ItemStack, modify native inventory, or mark a price paid. */
public final class StockOfferProbe {
    public enum PriceKind { ONE_VIRTUAL_KEY, ITEM_COST, ISSUED_KEY }
    public enum State { MATCH_HELD_UNSETTLED, NO_CURRENT_AUTHORITY, PRICE_MISMATCH, SOURCE_CHANGED, SCOPE_MISMATCH, STOCK_CHANGED, OCCUPIED, REWARD_MISMATCH }
    public record Outcome(State state,String projectedInventory,String item,int count){}
    private StockOfferProbe(){}
    private static Outcome no(State s){return new Outcome(s,"","",0);}
    /** Same stable slot framing as the strict native stock reader; caller supplies a verified native snapshot. */
    public static String slotDigest(Map<Integer,class_2487> data,int debit,int award){
        try{
            var bytes=new ByteArrayOutputStream();
            try(var stream=new DataOutputStream(bytes)){
                for(var row:new TreeMap<>(data).entrySet()){
                    if(row.getKey()==debit||row.getKey()==award)continue;
                    var wire=row.getValue().toString().getBytes(StandardCharsets.UTF_8);
                    stream.writeInt(row.getKey());stream.writeInt(wire.length);stream.write(wire);
                }
            }
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        }catch(IOException|NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    public static Outcome inspect(OfferJournal.HeldSnapshot history,ConfiguredOffer.QuoteBasis current,PriceKind kind,
            UUID owner,UUID attempt,OfferJournal.StockBasis observed,Map<Integer,class_2487> inventory,String expectedReward,
            class_1799 proposed,class_7225.class_7874 registry){
        if(history==null||!history.reviewedNow())return no(State.NO_CURRENT_AUTHORITY);
        var terms=history.terms();
        if(kind!=PriceKind.ONE_VIRTUAL_KEY||current==null||!current.key().equals(terms.identity().key()))return no(State.PRICE_MISMATCH);
        if(!current.crate().equals(terms.identity().crate())||!current.digest().equals(terms.digest()))return no(State.SOURCE_CHANGED);
        if(observed==null||!history.owner().equals(owner)||!history.attempt().equals(attempt)
                ||!observed.lease().equals(history.stock().lease())||!observed.realm().equals(history.stock().realm())
                ||!observed.epoch().equals(history.stock().epoch())||observed.slot()!=history.stock().slot())return no(State.SCOPE_MISMATCH);
        if(inventory==null||!observed.primary().equals(history.stock().primary())
                ||!observed.other().equals(history.stock().other())||!observed.other().equals(slotDigest(inventory,-1,observed.slot())))return no(State.STOCK_CHANGED);
        if(inventory.containsKey(observed.slot()))return no(State.OCCUPIED);
        var row=current.describe(terms.reward()).orElse(null);
        if(row==null||!terms.reward().equals(expectedReward)||!row.rarity().equals(terms.rarity())||!row.item().equals(terms.item())
                ||row.quantity()!=terms.quantity()||proposed==null||registry==null||proposed.method_7960())return no(State.REWARD_MISMATCH);
        // Compare the complete native codec image, not just raw item and count. Distinct metadata is not equivalent.
        var ops=registry.method_57093(class_2509.field_11560);
        var generated=new UpstreamCatalogue.Picture(terms.item(),terms.quantity()).nativeStack(registry);
        var expected=class_1799.field_51397.encodeStart(ops,generated).result().orElse(null);
        var actual=class_1799.field_51397.encodeStart(ops,proposed).result().orElse(null);
        if(!(actual instanceof class_2487 stack)||!stack.equals(expected))return no(State.REWARD_MISMATCH);
        var detached=stack.method_10553();detached.method_10567("Slot",(byte)observed.slot());
        var forecast=new TreeMap<>(inventory);forecast.put(observed.slot(),detached);
        return new Outcome(State.MATCH_HELD_UNSETTLED,slotDigest(forecast,-1,-1),terms.item(),terms.quantity());
    }
}
