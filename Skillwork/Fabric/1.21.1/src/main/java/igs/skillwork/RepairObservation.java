// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import igs.skillwork.mixin.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.*;

/** Bounded native paid repair only: inventory acceptance precedes any optional bookkeeping. */
public final class RepairObservation {
    static final boolean ENABLED=MiningFabric.ENABLED&&"1".equals(System.getenv("SKILLWORK_REPAIR_PREVIEW"));
    private static final String TAG="SkillworkRepairV1";
    private static final ThreadLocal<Boolean> breaking=new ThreadLocal<>();
    record Provenance(UUID id,int stage,int wear){}
    private static final class Stock {
        static final class_1792 PICK=item("iron_pickaxe"),IRON=item("iron_ingot"),STICK=item("stick");
        static final class_2248 TABLE=block("crafting_table"),STONE=block("stone"),COAL=block("coal_ore");
        private static class_1792 item(String key){return class_7923.field_41178.method_10223(class_2960.method_60654("minecraft:"+key));}
        private static class_2248 block(String key){return class_7923.field_41175.method_10223(class_2960.method_60654("minecraft:"+key));}
    }
    private static boolean simple(class_1799 item,class_1792 stock){
        return item.method_7947()==1&&!item.method_7960()&&class_1799.method_31577(item,new class_1799(stock));
    }
    private static boolean same(class_1799 item,Provenance marker,int penalty){
        if(item.method_7960()||item.method_7947()!=1||item.method_7909()!=Stock.PICK
           ||item.method_7936()!=250||item.method_7919()<0||item.method_7919()>=250
           ||!Objects.equals(read(item),marker))return false;
        var expected=new class_1799(Stock.PICK);expected.method_7974(item.method_7919());
        if(penalty!=0)expected.method_57379(class_9334.field_49639,penalty);
        if(marker!=null)stamp(expected,marker);
        return class_1799.method_31577(item,expected);
    }
    static Provenance read(class_1799 item){
        var custom=item.method_57824(class_9334.field_49628);if(custom==null)return null;
        var all=custom.method_57461();
        if(all.method_10546()!=1||!all.method_10573(TAG,10))return null;
        var sub=all.method_10562(TAG);
        if(sub.method_10546()!=3||!sub.method_25928("id")||!sub.method_10573("step",3)||!sub.method_10573("wear",3))return null;
        int stage=sub.method_10550("step"),wear=sub.method_10550("wear");
        return stage>=0&&stage<=6&&wear>=0&&wear<250?new Provenance(sub.method_25926("id"),stage,wear):null;
    }
    private static int cost(int stage){return (1<<stage)-1;}
    private static void stamp(class_1799 item,Provenance mark){
        var root=new class_2487();var sub=new class_2487();sub.method_25927("id",mark.id());
        sub.method_10569("step",mark.stage());sub.method_10569("wear",mark.wear());root.method_10566(TAG,sub);
        item.method_57379(class_9334.field_49628,class_9279.method_57456(root));
    }
    static boolean markedPick(class_1799 i){var m=read(i);return ENABLED&&m!=null&&same(i,m,cost(m.stage()));}
    public static boolean mined(class_3218 w,class_3222 p,class_2338 where,BooleanSupplier nativeBreak){
        if(!ENABLED||breaking.get()!=null||MiningFabric.repair(w.method_8503())==null||!MiningFabric.player(w,p)
           ||!w.method_8505(p,where)||!p.method_56093(where,1d))return nativeBreak.getAsBoolean();
        var item=p.method_6047();var mark=read(item);int wear=item.method_7919();
        if(mark==null||mark.wear()!=wear||!same(item,mark,cost(mark.stage()))||wear>=249)return nativeBreak.getAsBoolean();
        var nativeBlock=w.method_8320(where).method_26204();
        if(nativeBlock!=Stock.STONE&&nativeBlock!=Stock.COAL)return nativeBreak.getAsBoolean();
        int slot=p.method_31548().field_7545;var conn=p.field_13987;breaking.set(true);
        try{
            boolean broken=nativeBreak.getAsBoolean();
            if(broken&&w.method_8320(where).method_26215()&&MiningFabric.player(w,p)&&p.field_13987==conn
               &&p.method_31548().field_7545==slot&&p.method_6047()==item&&item.method_7919()==wear+1&&same(item,mark,cost(mark.stage())))
                stamp(item,new Provenance(mark.id(),mark.stage(),wear+1));
            return broken;
        }finally{breaking.remove();}
    }
    private static Set<class_1799> ownedRefs(class_3222 p){
        var items=Collections.newSetFromMap(new IdentityHashMap<class_1799,Boolean>());
        items.addAll(p.method_31548().field_7547);return items;
    }
    private static class_1799 added(class_3222 p,Set<class_1799> before,int damage,Provenance marker,int penalty){
        class_1799 answer=null;
        for(var item:p.method_31548().field_7547){
            if(before.contains(item)||item.method_7919()!=damage||!same(item,marker,penalty))continue;
            if(answer!=null)return null;answer=item;
        }
        return answer;
    }
    private static boolean table(class_1714 m,class_3218 w){
        return ((RepairCraftAccess)m).skillwork$craftContext().method_17396((l,x)->l==w&&l.method_8320(x).method_26204()==Stock.TABLE,false);
    }
    private static boolean anvil(class_1706 m,class_3218 w){
        return ((RepairCombinerAccess)m).skillwork$repairContext().method_17396((l,x)->l==w&&l.method_8320(x).method_26204() instanceof class_2199,false);
    }
    private static boolean exactIngredients(class_1714 m){
        for(int i=1;i<=9;i++){
            var item=m.method_7611(i).method_7677();
            if(i<=3){if(!simple(item,Stock.IRON))return false;}
            else if(i==5||i==8){if(!simple(item,Stock.STICK))return false;}
            else if(!item.method_7960())return false;
        }
        return true;
    }
    public static void click(class_1703 m,int slot,int btn,class_1713 mode,class_1657 who,Runnable vanilla){
        if(!ENABLED||who.getClass()!=class_3222.class||btn!=0||mode!=class_1713.field_7794||m!=who.field_7512
           ||!m.method_34255().method_7960()){
            vanilla.run();return;
        }
        var p=(class_3222)who;var w=p.method_51469();var writer=MiningFabric.repair(w.method_8503());
        if(writer==null||!MiningFabric.player(w,p)||!m.method_7597(p)){
            vanilla.run();return;
        }
        if(m.getClass()==class_1714.class&&slot==0){
            var craft=(class_1714)m;
            if(!table(craft,w)||!exactIngredients(craft)||!simple(m.method_7611(0).method_7677(),Stock.PICK)){
                vanilla.run();return;
            }
            var before=ownedRefs(p);var conn=p.field_13987;
            vanilla.run();
            if(p.field_7512!=m||p.field_13987!=conn||!MiningFabric.player(w,p))return;
            for(int i=1;i<=9;i++)if(!craft.method_7611(i).method_7677().method_7960())return;
            var accepted=added(p,before,0,null,0);if(accepted==null)return;
            var id=UUID.randomUUID();
            if(writer.registerRepair(id,p.method_5667()))stamp(accepted,new Provenance(id,0,0));
            return;
        }
        if(m.getClass()!=class_1706.class||slot!=2){vanilla.run();return;}
        var a=(class_1706)m;
        var left=a.method_7611(0).method_7677();var right=a.method_7611(1).method_7677();var preview=a.method_7611(2).method_7677();
        var mark=read(left);var rename=((RepairAnvilAccess)a).skillwork$rename();
        if(mark==null||mark.stage()>=6||mark.wear()!=left.method_7919()||left.method_7919()<=0||!same(left,mark,cost(mark.stage()))
           ||!simple(right,Stock.IRON)||(rename!=null&&!rename.isEmpty())||!anvil(a,w)||a.method_17369()!=1<<mark.stage()
           ||!same(preview,mark,cost(mark.stage()+1))||preview.method_7919()!=Math.max(0,mark.wear()-62)){
            vanilla.run();return;
        }
        int paid=a.method_17369(),lvl=p.field_7520,newWear=preview.method_7919();var before=ownedRefs(p);var conn=p.field_13987;
        vanilla.run();
        if(p.field_7512!=m||p.field_13987!=conn||!MiningFabric.player(w,p)||lvl-p.field_7520!=paid
           ||!a.method_7611(0).method_7677().method_7960()||!a.method_7611(1).method_7677().method_7960()
           ||!a.method_7611(2).method_7677().method_7960())return;
        var moved=added(p,before,newWear,mark,cost(mark.stage()+1));if(moved==null)return;
        // Advance the physical item to the next immutable observation. A stale snapshot reuses the old event.
        stamp(moved,new Provenance(mark.id(),mark.stage()+1,newWear));
        var event=UUID.nameUUIDFromBytes(("skillwork:repair:v1:"+mark.id()+":"+mark.stage()).getBytes(StandardCharsets.US_ASCII));
        writer.claimRepair(mark.id(),new XpStore.Award(event,p.method_5667(),XpStore.Skill.REPAIR,10L*(mark.wear()-newWear)));
    }
    private RepairObservation(){}
}
