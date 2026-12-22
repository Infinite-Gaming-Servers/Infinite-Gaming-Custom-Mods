package dev.igs.crates.preview;

import dev.igs.recovery.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import static dev.igs.crates.preview.NativeStockProjection.*;
import static dev.igs.recovery.NativeOfferPlanner.Request;

public final class StockCases{
 private StockCases(){}
 static final UUID OWNER=new UUID(0x50524f4aL,1), ATTEMPT=new UUID(0x50524f4aL,2), LEASE=new UUID(0x50524f4aL,3);
 static final String REALM="isolated-slot-realm",EPOCH="isolated-slot-epoch-01";
 static void ck(String id,String name,boolean ok){if(!ok)throw new AssertionError(id+" "+name);System.out.println("PASS "+id+" "+name);}
 static byte[] export(CompoundTag tag)throws IOException{var b=new ByteArrayOutputStream();NbtIo.writeCompressed(tag,b);return b.toByteArray();}
 static CompoundTag row(StockWire w,ItemStack stack,int s){var t=w.encode(stack).copy();t.putByte("Slot",(byte)s);return t;}
 static CompoundTag baseline(StockWire w,UUID owner){
    var d=new CompoundTag();d.putUUID("UUID",owner);d.putInt("DataVersion",version());var l=new ListTag();
    l.add(row(w,new ItemStack(Items.IRON_INGOT,8),0));l.add(row(w,new ItemStack(Items.PAPER,1),3));l.add(row(w,new ItemStack(Items.STICK,2),150));d.put("Inventory",l);return d;
 }
 static ListTag inv(CompoundTag d){return d.getList("Inventory",Tag.TAG_COMPOUND);}
 interface Check {void run()throws Exception;}
 static boolean denied(Check action)throws Exception{try{action.run();return false;}catch(IOException|IllegalArgumentException e){return true;}}
 static Outcome show(HeldStockReader.Observed h,ConfiguredOffer.Basis b,Price k,Image im,String name,ItemStack s,StockWire w){
    return NativeStockProjection.inspect(h,b,k,OWNER,ATTEMPT,LEASE,REALM,EPOCH,2,im,name,s,w);
 }
 static Request req(UUID o,UUID a,UUID l,Image im){return new Request(o,a,l,2,im.primary(),im.companions(2));}
 public static void run(String stage,Path home,StockWire w,OfferMatrix.Reader read,ItemStack tagged)throws Exception{
    boolean first=stage.equals("before");if(!first&&!stage.equals("after"))throw new IllegalArgumentException();
    Path copy=home.resolve("copied-gold"),file=home.resolve("detached-stock.nbt");
    if(first){ProjectionSql.seedCopy(copy);Files.write(file,export(baseline(w,OWNER)),StandardOpenOption.CREATE_NEW);}
    var source=read.read(copy,"gold").orElseThrow();var updated=ProjectionSql.change(copy,read,true,false);var other=ProjectionSql.change(copy,read,false,true);ProjectionSql.change(copy,read,false,false);
    var bytes=Files.readAllBytes(file);var image=capture(bytes,w);var q=req(OWNER,ATTEMPT,LEASE,image);int port=Integer.parseInt(System.getenv("OFFER_PORT"));
    var ledger=HeldStockReader.verifiedLocal(port,System.getenv("OFFER_READ"),System.getenv("OFFER_CA"));var planner=NativeOfferPlanner.verifiedLocal(port,"offer_writer",System.getenv("OFFER_WRITE"),System.getenv("OFFER_CA"));
    var plain=new ItemStack(Items.DIAMOND,4);var expected=baseline(w,OWNER);inv(expected).add(row(w,plain,2));var forecast=capture(export(expected),w).inventory();
    if(!first){
      var historic=ledger.inspect(q).orElseThrow();
      ck("SP15","fresh JVM after abrupt database restart sees the original four-diamond plan but not the withdrawn review",historic.terms().quantity()==4&&show(historic,source,Price.ONE_VIRTUAL_KEY,image,"gem",plain,w).state()==State.NO_CURRENT_AUTHORITY);
      ProjectionSql.authority(source);var restored=ledger.inspect(q).orElseThrow();
      ck("SP16","restoring the original review permits only the same detached inventory forecast after restart",show(restored,source,Price.ONE_VIRTUAL_KEY,image,"gem",plain,w).forecast().equals(forecast)&&!image.occupied(2));
      ck("SP17","read-only retry preserves the original plan and its native bytes without a reroll, charge, reservation, vote or receipt",planner.planFirst(source,q,()->{throw new AssertionError("redraw");}).orElseThrow().terms().orElseThrow().quantity()==4&&Arrays.equals(bytes,Files.readAllBytes(file))&&ProjectionSql.audit(2,2,2));
      return;
    }
    var dup=baseline(w,OWNER);inv(dup).add(row(w,plain,0));
    ck("SN01","duplicate occupied slot indices rejected by the detached reader",denied(()->capture(export(dup),w)));
    var bad=baseline(w,OWNER);bad.putInt("DataVersion",version()-1);
    ck("SN02","a native save from another data version cannot supply a basis",denied(()->capture(export(bad),w)));
    var tail=Arrays.copyOf(bytes,bytes.length+1);ck("SN03","extra compressed data cannot be omitted from accepted stock identity",denied(()->capture(tail,w)));
    var invalid=baseline(w,OWNER);inv(invalid).getCompound(0).putInt("unrecognized",3);
    ck("SN04","noncanonical item data cannot disappear during registry decode and reencode",denied(()->capture(export(invalid),w)));
    var wrong=baseline(w,OWNER);inv(wrong).getCompound(0).putByte("Slot",(byte)99);
    ck("SN05","unrecognized stock slot cannot silently enter the companion hash",denied(()->capture(export(wrong),w)));
    ck("SN06","native save roundtrip preserves actual owner, signed-byte stock slots, and occupied companion rows",image.owner().equals(OWNER)&&image.occupied(0)&&image.occupied(3)&&image.occupied(150)&&!image.occupied(2));
    ProjectionSql.setup(OWNER,source);
    ck("SP01","read-only preflight cannot create or invent an unplanned attempt",ledger.inspect(q).isEmpty()&&ProjectionSql.audit(0,1,1));
    var actual=planner.planFirst(source,q,()->0d).orElseThrow();var h=ledger.inspect(q).orElseThrow();
    ck("SP02","current review, immutable SQL binding, actual stock bytes and companion basis agree",h.reviewedAtRead()&&h.request().equals(q)&&h.terms().equals(actual.terms().orElseThrow()));
    var ok=show(h,source,Price.ONE_VIRTUAL_KEY,image,"gem",plain,w);
    ck("SP03","held forecast equals independent native serialization of the four diamonds in the empty slot",ok.state()==State.MATCH_HELD_UNSETTLED&&ok.item().equals("minecraft:diamond")&&ok.count()==4&&ok.forecast().equals(forecast)&&!image.occupied(2));
    ck("SP04","neither item-cost nor issued-key inventory lanes can satisfy the recorded virtual fee",show(h,source,Price.ITEM_COST,image,"gem",plain,w).state()==State.PRICE_MISMATCH&&show(h,source,Price.ISSUED_KEY,image,"gem",plain,w).state()==State.PRICE_MISMATCH);
    ck("SP05","named alternate key cannot project the normal-key plan",show(h,other,Price.ONE_VIRTUAL_KEY,image,"gem",plain,w).state()==State.PRICE_MISMATCH);
    ck("SP06","revised nine-diamond configuration is not the historical four-diamond basis",show(h,updated,Price.ONE_VIRTUAL_KEY,image,"gem",plain,w).state()==State.SOURCE_CHANGED);
    ck("SP07","another owner, attempt or lease cannot obtain the immutable SQL binding",ledger.inspect(req(new UUID(1,9),ATTEMPT,LEASE,image)).isEmpty()&&ledger.inspect(req(OWNER,new UUID(2,9),LEASE,image)).isEmpty()&&ledger.inspect(req(OWNER,ATTEMPT,new UUID(3,9),image)).isEmpty());
    ck("SP08","realm, generation epoch and reserved slot cannot be changed for an existing observation",
      inspect(h,source,Price.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,LEASE,"other",EPOCH,2,image,"gem",plain,w).state()==State.SCOPE_MISMATCH&&inspect(h,source,Price.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,LEASE,REALM,"other",2,image,"gem",plain,w).state()==State.SCOPE_MISMATCH&&inspect(h,source,Price.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,LEASE,REALM,EPOCH,8,image,"gem",plain,w).state()==State.SCOPE_MISMATCH);
    var side=baseline(w,OWNER);inv(side).remove(0);var changedStock=capture(export(side),w);
    ck("SP09","changed companion inventory cannot supply the original bound stock bytes or projected state",ledger.inspect(req(OWNER,ATTEMPT,LEASE,changedStock)).isEmpty()&&show(h,source,Price.ONE_VIRTUAL_KEY,changedStock,"gem",plain,w).state()==State.STOCK_CHANGED);
    ck("SP10","native item metadata, wrong quantity, wrong native item and alternate reward cannot project as the chosen diamond stack",
       show(h,source,Price.ONE_VIRTUAL_KEY,image,"gem",tagged,w).state()==State.REWARD_MISMATCH&&show(h,source,Price.ONE_VIRTUAL_KEY,image,"gem",new ItemStack(Items.DIAMOND,3),w).state()==State.REWARD_MISMATCH&&show(h,source,Price.ONE_VIRTUAL_KEY,image,"gem",new ItemStack(Items.EMERALD,4),w).state()==State.REWARD_MISMATCH&&show(h,source,Price.ONE_VIRTUAL_KEY,image,"gold",plain,w).state()==State.REWARD_MISMATCH);
    ck("SP11","a saved UUID different from the bound owner refuses projection",show(h,source,Price.ONE_VIRTUAL_KEY,capture(export(baseline(w,new UUID(1,9))),w),"gem",plain,w).state()==State.SCOPE_MISMATCH);
    UUID o2=new UUID(7,10),a2=new UUID(7,11),l2=new UUID(7,12);var full=baseline(w,o2);inv(full).add(row(w,new ItemStack(Items.EMERALD,1),2));var occupied=capture(export(full),w);
    ProjectionSql.setup(o2,source);var q2=req(o2,a2,l2,occupied);planner.planFirst(source,q2,()->0d).orElseThrow();
    ck("SP12","exact matching but occupied SQL-bound destination never overwrites, combines, or selects a different slot",
       inspect(ledger.inspect(q2).orElseThrow(),source,Price.ONE_VIRTUAL_KEY,o2,a2,l2,REALM,EPOCH,2,occupied,"gem",plain,w).state()==State.OCCUPIED);
    ProjectionSql.credit(OWNER,0);
    ck("SP13","withdrawing the funded key blocks a fresh observation without destroying the old plan",show(ledger.inspect(q).orElseThrow(),source,Price.ONE_VIRTUAL_KEY,image,"gem",plain,w).state()==State.NO_CURRENT_AUTHORITY);
    ProjectionSql.credit(OWNER,1);ProjectionSql.enabled(false);
    ck("SP18","an inactive protected epoch stops a fresh projection of the previously reviewed and funded quote",!ledger.inspect(q).orElseThrow().reviewedAtRead());
    ProjectionSql.enabled(true);ProjectionSql.enrolled(OWNER,false);
    ck("SP19","removing the independent owner enrollment blocks projection even with a current review and matching credit",!ledger.inspect(q).orElseThrow().reviewedAtRead());
    ProjectionSql.enrolled(OWNER,true);ProjectionSql.authority(updated);
    ck("SP14","source review withdrawn; observer cannot insert plans, approve terms, or change a balance",!ledger.inspect(q).orElseThrow().reviewedAtRead()&&ProjectionSql.readOnly()&&ProjectionSql.audit(2,2,2));
 }
}
