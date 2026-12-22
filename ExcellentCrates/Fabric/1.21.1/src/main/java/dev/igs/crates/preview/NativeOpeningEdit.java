package dev.igs.crates.preview;

import java.util.*;
import net.minecraft.*;
import dev.igs.crates.preview.OpeningSaveJournal.*;

/** Computes only detached, codec-checked stock edits. It never touches a player, consumes a ticket or writes a save. */
public final class NativeOpeningEdit {
    private NativeOpeningEdit(){}
    public static final class Prepared {
        private final int debit, award;
        private final class_1799 change, reward;
        private Prepared(int d,int a,class_1799 c,class_1799 r){debit=d;award=a;change=c;reward=r;}
        public int debitSlot(){return debit;}
        public int awardSlot(){return award;}
        /** Empty Optional: do not edit any price slot. Present empty ItemStack: remove the exact spent stack. */
        public Optional<class_1799> remainder(){return change==null?Optional.empty():Optional.of(change.method_7972());}
        public class_1799 reward(){return reward.method_7972();}
    }
    private static class_2487 encode(class_7225.class_7874 reg,class_1799 s,int slot){
        var n=class_1799.field_51397.encodeStart(reg.method_57093(class_2509.field_11560),s).result().orElseThrow();
        if(!(n instanceof class_2487 t))throw new IllegalStateException("Expected native compound");
        t=t.method_10553();t.method_10567("Slot",(byte)slot);return t;
    }
    /** The caller supplies the independently read predecessor and current in-memory native stock on the server thread. */
    public static Optional<Prepared> prepare(Plan plan,Image prior,Map<Integer,class_2487> memory,Set<String> tags,class_7225.class_7874 reg){
        if(!OpeningSaveJournal.isPredecessor(plan,prior)||memory==null||tags==null||reg==null||!prior.tags().equals(tags)
                ||plan.award()<0||plan.award()>35||memory.containsKey(plan.award()))return Optional.empty();
        var stock=new TreeMap<Integer,class_2487>();
        for(var row:memory.entrySet()){
            var n=row.getValue();Integer i=row.getKey();
            if(i==null||n==null||!n.method_10573("Slot",1)||n.method_10571("Slot")!=(byte)i.intValue())return Optional.empty();
            stock.put(i,n.method_10553());
        }
        if(!prior.slots().equals(StockOfferProbe.slotDigest(stock,-1,-1)))return Optional.empty();
        final class_1799 change;
        if(plan.mode()==Mode.ITEM){
            if(plan.debit()<0||plan.debit()>35||plan.debit()==plan.award()||plan.take()<1||plan.before()<plan.take())return Optional.empty();
            var original=new UpstreamCatalogue.Picture(plan.material(),plan.before()).nativeStack(reg);
            if(!encode(reg,original,plan.debit()).equals(stock.get(plan.debit())))return Optional.empty();
            int left=plan.before()-plan.take();
            if(left==0){change=class_1799.field_8037;stock.remove(plan.debit());}
            else{change=new UpstreamCatalogue.Picture(plan.material(),left).nativeStack(reg);stock.put(plan.debit(),encode(reg,change,plan.debit()));}
        }else{if(plan.debit()!=-1)return Optional.empty();change=null;}
        var reward=new UpstreamCatalogue.Picture(plan.rewardItem(),plan.rewardCount()).nativeStack(reg);
        stock.put(plan.award(),encode(reg,reward,plan.award()));
        return plan.projected().equals(StockOfferProbe.slotDigest(stock,-1,-1))
                ?Optional.of(new Prepared(plan.debit(),plan.award(),change,reward)):Optional.empty();
    }
}
