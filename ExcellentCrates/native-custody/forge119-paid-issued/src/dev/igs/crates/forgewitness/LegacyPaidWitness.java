package dev.igs.crates.forgewitness;

import java.io.*;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;

// Deliberately detached witness only: never touches a live player, file writer, login or receipt database.
public final class LegacyPaidWitness {
    public static final String MARK="igs_slot_legacy119_receipt",KEY="igs_crates_fixture_issued_legacy119";
    public static final String CARRIER="minecraft:tripwire_hook",CATEGORY="fixture-issued-gold-forge119",
        FORMAT="igs.fixture.issued.forge119.v1",ORIGIN="PRIVATE_FIXTURE_SERVER",
        REALM="isolated-slot-realm",EPOCH="isolated-forge119-custody-01";
    public static final int COST=3,ITEM_SLOT=0,KEY_SLOT=3;
    private static final Set<String> REWARDS=Set.of("minecraft:gold_ingot","minecraft:diamond","minecraft:emerald");
    public enum Mode { ITEM_COST, ISSUED_KEY }
    public record Bound(UUID owner,UUID attempt,UUID prior,UUID serial,Mode mode,long generation,
                         int award,int count,String item,int quantity,String base,String other,String binding){
        public Bound{
            if(owner==null||attempt==null||mode==null||generation<1||(generation==1)!=(prior==null)||attempt.equals(prior)
                ||award<0||award>35||award==ITEM_SLOT||award==KEY_SLOT||!REWARDS.contains(item)||quantity<1||quantity>64
                ||!hash(base)||!hash(other)||!hash(binding)
                ||(mode==Mode.ITEM_COST?(serial!=null||count<COST||count>64):(serial==null||count!=1)))
                throw new IllegalArgumentException("Unverified version-specific custody quote");
        }
        int debit(){return mode==Mode.ITEM_COST?ITEM_SLOT:KEY_SLOT;}
    }
    public record Pair(String canonical,String backup){}
    private LegacyPaidWitness(){}
    private static boolean hash(String a){return a!=null&&a.matches("[a-f0-9]{64}");}
    private static void require(boolean yes)throws IOException{if(!yes)throw new IOException("Held detached Forge 1.19.2 paid/issued observation");}
    public static CompoundTag key(UUID owner,UUID serial){
        var v=new CompoundTag();
        v.putString("serial",serial.toString());v.putString("owner",owner.toString());v.putString("world",REALM);
        v.putString("epoch",EPOCH);v.putString("crate",CATEGORY);v.putString("format",FORMAT);
        v.putString("origin",ORIGIN);v.putInt("slot",KEY_SLOT);
        return v;
    }
    public static CompoundTag mark(Bound q){
        var v=new CompoundTag();
        v.putString("attempt",q.attempt().toString());v.putString("owner",q.owner().toString());
        if(q.prior()!=null)v.putString("previous",q.prior().toString());
        if(q.serial()!=null)v.putString("serial",q.serial().toString());
        v.putString("world",REALM);v.putString("epoch",EPOCH);v.putString("mode",q.mode().name());
        v.putString("binding",q.binding());v.putLong("generation",q.generation());v.putInt("debitSlot",q.debit());v.putInt("awardSlot",q.award());
        return v;
    }
    public static String other(byte[] exact,UUID owner,Mode mode,int award)throws IOException{
        return other(LegacySavedWitness.image(exact,owner),mode==Mode.ITEM_COST?ITEM_SLOT:KEY_SLOT,award);
    }
    private static String other(LegacySavedWitness.Image i,int debit,int award)throws IOException{
        var b=new ByteArrayOutputStream();
        try(var d=new DataOutputStream(b)){
            for(var e:new TreeMap<>(i.inventory()).entrySet()){
                if(e.getKey()==debit||e.getKey()==award)continue;
                byte[] raw=e.getValue().toString().getBytes(StandardCharsets.UTF_8);
                d.writeInt(e.getKey());d.writeInt(raw.length);d.write(raw);
            }
        }
        return FreeQuote.sha(b.toByteArray());
    }
    public static boolean before(byte[] nativeBase,Bound q)throws IOException{
        return before(LegacySavedWitness.image(nativeBase,q.owner()),q);
    }
    private static CompoundTag nativeTag(CompoundTag a){return a.getCompound("tag");}
    private static boolean legacy(CompoundTag a){
        var p=nativeTag(a);
        return p.contains("PublicBukkitValues")||p.contains("excellentcrates:crate_key.id")||p.contains("igs_crates_fixture_issued_identity");
    }
    private static boolean sameMarker(CompoundTag a,Bound q){
        return nativeTag(a).getCompound(MARK).getString("attempt").equals(q.attempt().toString());
    }
    private static boolean plainIron(CompoundTag a,int count){
        if(a==null)return count==0;
        return count>0&&a.getByte("Count")==count&&a.getAllKeys().equals(Set.of("Slot","Count","id"))
            &&"minecraft:iron_ingot".equals(a.getString("id"))&&ItemStack.of(a).getItem()==Items.IRON_INGOT;
    }
    private static boolean before(LegacySavedWitness.Image i,Bound q)throws IOException{
        var inv=i.inventory();
        if(!q.base().equals(i.hash())||!q.other().equals(other(i,q.debit(),q.award()))||inv.containsKey(q.award())
             ||inv.values().stream().anyMatch(x->legacy(x)||sameMarker(x,q)))return false;
        if(q.mode()==Mode.ITEM_COST)return plainIron(inv.get(ITEM_SLOT),q.count());
        var held=inv.get(KEY_SLOT);
        if(held==null||!CARRIER.equals(held.getString("id"))||held.getByte("Count")!=1||ItemStack.of(held).getItem()!=Items.TRIPWIRE_HOOK
            ||inv.values().stream().filter(x->nativeTag(x).contains(KEY)).count()!=1)return false;
        var kind=nativeTag(held);
        return kind.getAllKeys().equals(Set.of(KEY))&&kind.contains(KEY,Tag.TAG_COMPOUND)&&key(q.owner(),q.serial()).equals(kind.getCompound(KEY));
    }
    public static Pair read(Path directory,Bound q)throws IOException{
        var files=LegacySavedWitness.files(directory,q.owner());return inspect(files.canonical(),files.backup(),q);
    }
    public static Pair inspect(byte[] canonical,byte[] backup,Bound q)throws IOException{
        var p=LegacySavedWitness.image(canonical,q.owner());var b=LegacySavedWitness.image(backup,q.owner());
        require(before(b,q)&&!b.hash().equals(p.hash())&&q.other().equals(other(p,q.debit(),q.award())));
        // This controlled proof does not claim compatibility with unrelated player mutations in the same save.
        var x=p.doc().copy();var y=b.doc().copy();x.remove("Inventory");y.remove("Inventory");require(x.equals(y));
        var spot=p.inventory().get(q.award());
        require(spot!=null&&q.item().equals(spot.getString("id"))&&spot.getByte("Count")==q.quantity()
            &&nativeTag(spot).getAllKeys().equals(Set.of(MARK))&&nativeTag(spot).contains(MARK,Tag.TAG_COMPOUND)
            &&mark(q).equals(nativeTag(spot).getCompound(MARK))&&p.inventory().values().stream().filter(a->sameMarker(a,q)).count()==1);
        require(q.mode()==Mode.ITEM_COST?plainIron(p.inventory().get(ITEM_SLOT),q.count()-COST)
             :!p.inventory().containsKey(KEY_SLOT)&&p.inventory().values().stream().noneMatch(a->nativeTag(a).contains(KEY)||legacy(a)));
        return new Pair(p.hash(),b.hash());
    }
}
