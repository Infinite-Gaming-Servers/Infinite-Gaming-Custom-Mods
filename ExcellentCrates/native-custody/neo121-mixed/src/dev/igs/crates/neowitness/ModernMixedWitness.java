package dev.igs.crates.neowitness;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.*;
import static dev.igs.crates.neowitness.MixedQuote.*;
import static dev.igs.crates.neowitness.ModernSavedWitness.*;

/** Read-only detached evidence; the candidate has no stack creation, save or load entry point. */
final class ModernMixedWitness {
    static final String MARKER="igs_slot_mixed_receipt", KEY="igs_crates_fixture_issued_identity", LEGACY="PublicBukkitValues";
    private ModernMixedWitness(){}
    private static void check(boolean x)throws IOException{if(!x)throw new IOException("Unverified bounded NeoForge mixed witness");}
    static CompoundTag custom(CompoundTag raw){return raw.getCompound("components").getCompound(CUSTOM);}
    private static boolean possibleKey(CompoundTag t){return custom(t).contains(KEY)||custom(t).contains(LEGACY);}
    static CompoundTag issued(UUID owner,UUID serial){
        var data=new CompoundTag();
        data.putString("serial",serial.toString());data.putString("owner",owner.toString());
        data.putString("world",REALM);data.putString("epoch",EPOCH);data.putString("crate",CATEGORY);
        data.putString("format",FORMAT);data.putString("origin",ORIGIN);data.putInt("slot",KEY_SLOT);
        return data;
    }
    static CompoundTag marker(MixedQuote q){
        var data=new CompoundTag();
        data.putString("attempt",q.attempt().toString());data.putString("owner",q.owner().toString());
        if(q.serial()!=null)data.putString("serial",q.serial().toString());
        if(q.prior()!=null)data.putString("previous",q.prior().toString());
        data.putString("world",REALM);data.putString("epoch",EPOCH);data.putString("mode",q.mode().name());
        data.putString("binding",q.binding());data.putString("rarity",q.pin().tier());data.putString("reward",q.pin().name());
        data.putString("review",q.pin().digest());data.putString("dailyZone",q.pin().daily().zone());
        data.putLong("previousDailyUntil",q.pin().previousDue());data.putLong("generation",q.generation());
        data.putInt("debitSlot",q.debit());data.putInt("awardSlot",q.award());
        return data;
    }
    static String others(Image image,int debit,int award)throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(bytes)){
            for(var e:new TreeMap<>(image.inventory()).entrySet()){
                if(e.getKey()==debit||e.getKey()==award)continue;
                // Pinned Fabric 1.21.1 exact CompoundTag SNBT wire. Actual compound matching below is also required.
                var raw=e.getValue().toString().getBytes(StandardCharsets.UTF_8);
                out.writeInt(e.getKey());out.writeInt(raw.length);out.write(raw);
            }
        }
        return FreeQuote.sha(bytes.toByteArray());
    }
    private static boolean amount(CompoundTag s,int n){
        return s.contains("count")?s.contains("count",Tag.TAG_INT)&&s.getInt("count")==n:n==1;
    }
    private static boolean plainIron(CompoundTag s,int n){
        return s==null?n==0:n>0&&IRON.equals(s.getString("id"))&&amount(s,n)&&!s.contains("components");
    }
    private static UUID uniqueUuid(CompoundTag n,String field){
        String txt=n.getString(field);try{var id=UUID.fromString(txt);return txt.equals(id.toString())?id:null;}
        catch(IllegalArgumentException e){return null;}
    }
    private static boolean approvedKey(CompoundTag raw,UUID owner,UUID expected){
        if(raw==null||!CARRIER.equals(raw.getString("id"))||!amount(raw,1))return false;
        var c=custom(raw);
        if(!c.getAllKeys().equals(Set.of(KEY))||!c.contains(KEY,Tag.TAG_COMPOUND))return false;
        var key=c.getCompound(KEY);var serial=uniqueUuid(key,"serial");
        return serial!=null&&(expected==null||serial.equals(expected))&&key.equals(issued(owner,serial));
    }
    // Non-debit preexisting component stacks may only be prior in-scope rewards (bound by preceding raw save hash),
    // or the single recognized fixture-issued key at its dedicated address. No unrelated or legacy tags.
    private static void reviewedPast(Image base,MixedQuote q)throws IOException {
        int keyCount=0;var priorSeen=new HashSet<Long>();
        for(var e:base.inventory().entrySet()){
            var raw=e.getValue();
            if(!raw.contains("components"))continue;
            var c=custom(raw);
            if(c.contains(KEY)){
                check(++keyCount==1&&e.getKey()==KEY_SLOT&&approvedKey(raw,q.owner(),null));continue;
            }
            check(c.getAllKeys().equals(Set.of(MARKER))&&c.contains(MARKER,Tag.TAG_COMPOUND));
            var old=c.getCompound(MARKER);
            check(old.contains("generation",Tag.TAG_LONG)&&old.getLong("generation")>0&&old.getLong("generation")<q.generation()
                &&priorSeen.add(old.getLong("generation"))&&old.contains("awardSlot",Tag.TAG_INT)&&old.getInt("awardSlot")==e.getKey()
                &&q.owner().equals(uniqueUuid(old,"owner"))&&MixedQuote.REALM.equals(old.getString("world"))
                &&MixedQuote.EPOCH.equals(old.getString("epoch"))&&MixedQuote.hash(old.getString("binding")));
        }
    }
    static Pair inspect(byte[] primary,byte[] old,MixedQuote q,RegistryAccess registries)throws IOException {
        check(primary!=null&&old!=null&&q!=null&&registries!=null);
        try {
            Image before=image(old,q.owner(),registries),after=image(primary,q.owner(),registries);
            check(q.base().equals(before.hash())&&!before.hash().equals(after.hash())&&before.shell().equals(after.shell()));
            check(!before.inventory().containsKey(q.award())&&q.other().equals(others(before,q.debit(),q.award()))
                &&q.other().equals(others(after,q.debit(),q.award())));
            reviewedPast(before,q);
            var a=new TreeMap<>(before.inventory());var b=new TreeMap<>(after.inventory());
            var reward=b.remove(q.award());
            check(reward!=null&&q.item().equals(reward.getString("id"))&&amount(reward,q.reward())
                &&custom(reward).getAllKeys().equals(Set.of(MARKER))&&custom(reward).contains(MARKER,Tag.TAG_COMPOUND)
                &&marker(q).equals(custom(reward).getCompound(MARKER)));
            if(q.mode()==Mode.ITEM_COST){
                check(plainIron(a.remove(ITEM_SLOT),q.count())&&plainIron(b.remove(ITEM_SLOT),q.count()-TAKE));
            }else if(q.mode()==Mode.ISSUED_KEY){
                check(approvedKey(a.remove(KEY_SLOT),q.owner(),q.serial())&&!b.containsKey(KEY_SLOT)
                    &&after.inventory().values().stream().noneMatch(ModernMixedWitness::possibleKey));
            }
            check(a.equals(b));
            return new Pair(after.hash(),before.hash());
        }catch(IllegalStateException|NoSuchElementException|ArithmeticException malformed){
            throw new IOException("Unsupported native mixed state",malformed);
        }
    }
}
