package dev.igs.crates.forgewitness;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.nbt.*;
import static dev.igs.crates.forgewitness.MixedQuote.*;
import static dev.igs.crates.forgewitness.LegacySavedWitness.*;

/** Exact legacy stock native read-only witness; ISSUED_KEY remains disabled on this target. */
final class LegacyMixedWitness {
    static final String MARKER="igs_slot_mixed_receipt";
    private LegacyMixedWitness(){}
    private static void check(boolean valid)throws IOException{
        if(!valid)throw new IOException("Unverified bounded Forge 1.19.2 mixed witness");
    }
    static CompoundTag custom(CompoundTag t){return t.getCompound("tag");}
    static CompoundTag marker(MixedQuote q){
        var data=new CompoundTag();
        data.putString("attempt",q.attempt().toString());data.putString("owner",q.owner().toString());
        if(q.prior()!=null)data.putString("previous",q.prior().toString());
        data.putString("world",REALM);data.putString("epoch",EPOCH);data.putString("mode",q.mode().name());
        data.putString("binding",q.binding());data.putString("rarity",q.pin().tier());data.putString("reward",q.pin().name());
        data.putString("review",q.pin().digest());data.putString("dailyZone",q.pin().daily().zone());
        data.putLong("previousDailyUntil",q.pin().previousDue());data.putLong("generation",q.generation());
        data.putInt("debitSlot",q.debit());data.putInt("awardSlot",q.award());return data;
    }
    static String others(Image image,int debit,int award)throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(bytes)){
            for(var e:new TreeMap<>(image.inventory()).entrySet()){
                if(e.getKey()==debit||e.getKey()==award)continue;
                // Same frozen quote wire framing as current weighted authority, but 3120-native SNBT bytes are intentionally distinct.
                var raw=e.getValue().toString().getBytes(StandardCharsets.UTF_8);
                out.writeInt(e.getKey());out.writeInt(raw.length);out.write(raw);
            }
        }
        return FreeQuote.sha(bytes.toByteArray());
    }
    private static boolean plainIron(CompoundTag s,int n){
        return s==null?n==0:n>0&&IRON.equals(s.getString("id"))&&s.contains("Count",Tag.TAG_BYTE)&&s.getByte("Count")==n&&!s.contains("tag");
    }
    private static void reviewedPast(Image base,MixedQuote q)throws IOException {
        var priorSeen=new HashSet<Long>();
        for(var e:base.inventory().entrySet()){
            var raw=e.getValue();if(!raw.contains("tag"))continue;
            var c=custom(raw);
            check(c.getAllKeys().equals(Set.of(MARKER))&&c.contains(MARKER,Tag.TAG_COMPOUND));
            var old=c.getCompound(MARKER);String mode=old.getString("mode");
            check((mode.equals("ITEM_COST")||mode.equals("FREE_VIRTUAL"))&&old.contains("generation",Tag.TAG_LONG)
                &&old.getLong("generation")>0&&old.getLong("generation")<q.generation()&&priorSeen.add(old.getLong("generation"))
                &&old.contains("awardSlot",Tag.TAG_INT)&&old.getInt("awardSlot")==e.getKey()&&q.owner().toString().equals(old.getString("owner"))
                &&REALM.equals(old.getString("world"))&&EPOCH.equals(old.getString("epoch"))&&MixedQuote.hash(old.getString("binding")));
        }
    }
    static Pair inspect(byte[] primary,byte[] old,MixedQuote q)throws IOException {
        // The exact protected current carrier is minecraft:trial_key, which is absent in Minecraft 1.19.2.
        // Keep it unsupported even if a datapack/mod or handcrafted tag appears to provide a lookalike.
        check(primary!=null&&old!=null&&q!=null&&q.mode()!=Mode.ISSUED_KEY);
        try {
            Image before=image(old,q.owner(),true),after=image(primary,q.owner(),true);
            check(q.base().equals(before.hash())&&!before.hash().equals(after.hash())&&before.whole().equals(after.whole()));
            check(!before.inventory().containsKey(q.award())&&q.other().equals(others(before,q.debit(),q.award()))
                &&q.other().equals(others(after,q.debit(),q.award())));
            reviewedPast(before,q);
            var a=new TreeMap<>(before.inventory());var b=new TreeMap<>(after.inventory());
            var reward=b.remove(q.award());
            check(reward!=null&&q.item().equals(reward.getString("id"))&&reward.contains("Count",Tag.TAG_BYTE)&&reward.getByte("Count")==q.reward()
                &&custom(reward).getAllKeys().equals(Set.of(MARKER))&&custom(reward).contains(MARKER,Tag.TAG_COMPOUND)
                &&marker(q).equals(custom(reward).getCompound(MARKER)));
            if(q.mode()==Mode.ITEM_COST)check(plainIron(a.remove(ITEM_SLOT),q.count())&&plainIron(b.remove(ITEM_SLOT),q.count()-TAKE));
            check(a.equals(b));return new Pair(after.hash(),before.hash());
        }catch(IllegalStateException|NoSuchElementException|ArithmeticException malformed){
            throw new IOException("Unsupported native legacy mixed state",malformed);
        }
    }
}
