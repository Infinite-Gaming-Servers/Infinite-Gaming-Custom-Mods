// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import igs.skillwork.mixin.SmeltMenuAccess;
import java.util.concurrent.ThreadLocalRandom;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.*;

public final class SmeltObservation {
    private static final class_2960 RECIPE=class_2960.method_60654("minecraft:iron_ingot_from_smelting_raw_iron");
    private static final ThreadLocal<Taking> active=new ThreadLocal<>();
    private static final class Taking {
        final class_3218 world;final class_3222 owner;final class_3866 furnace;final Object connection;
        int witnessed,xp;boolean invalid;
        Taking(class_3218 w,class_3222 p,class_3866 f){world=w;owner=p;furnace=f;connection=p.field_13987;}
    }
    public static class_2960 recipe(){return RECIPE;}
    private static final class Stock {
        static final class_1792 RAW=item("raw_iron"),IRON=item("iron_ingot"),COAL=item("coal");
        private static class_1792 item(String k){return class_7923.field_41178.method_10223(class_2960.method_60654("minecraft:"+k));}
    }
    private static boolean plain(class_1799 i,class_1792 type){
        return !i.method_7960()&&class_1799.method_31577(i,new class_1799(type));
    }
    private static boolean single(class_1799 i,class_1792 type){return i.method_7947()==1&&plain(i,type);}
    public static boolean plainOutput(class_2609 f,class_1799 physical){return physical!=null&&f.method_5438(2)==physical&&single(physical,Stock.IRON);}
    private static FurnaceState state(class_2609 f){return (FurnaceState)f;}
    private static void clear(FurnaceState s){s.skillwork$ticket(null);s.skillwork$physical(null);}
    private static boolean actual(class_3218 w,class_2609 f){
        return f.getClass()==class_3866.class&&!f.method_11015()&&w.method_8321(f.method_11016())==f;
    }
    private static boolean noHopper(class_3218 w,class_2338 x){
        for(var d:class_2350.values())if(w.method_8321(x.method_10093(d)) instanceof class_2614)return false;
        return true;
    }
    private static Smelting.At bound(Smelting.Ticket t,class_3218 w,class_2609 f){
        return new Smelting.At(t,w.method_27983().method_29177().toString(),f.method_11016().method_10063());
    }
    public static void tick(class_1937 w,class_2609 f){
        if(!Smelting.ENABLED||!(w instanceof class_3218 l)||f.getClass()!=class_3866.class)return;
        var s=state(f);
        if(s.skillwork$pending()==null&&s.skillwork$ticket()==null&&s.skillwork$fuel()==null)return;
        if(!noHopper(l,f.method_11016())){
            s.skillwork$fuel(null);s.skillwork$pending(null);clear(s);return;
        }
        var waiting=s.skillwork$pending();
        if(waiting!=null&&(f.method_5438(0)!=waiting.raw()||!single(waiting.raw(),Stock.RAW)||!f.method_5438(2).method_7960()))
            s.skillwork$pending(null);
        var fuel=s.skillwork$fuel();
        if(fuel!=null&&(f.method_5438(1)!=fuel.item()||!single(fuel.item(),Stock.COAL)))s.skillwork$fuel(null);
        if(s.skillwork$ticket()!=null&&(!plainOutput(f,s.skillwork$physical())||!s.skillwork$oneRecipe()))
            clear(s);
    }
    public static boolean cook(class_1937 w,class_2609 f,class_8786<?> recipe,BooleanSupplier original){
        if(!Smelting.ENABLED||!(w instanceof class_3218 l)||f.getClass()!=class_3866.class)return original.getAsBoolean();
        var s=state(f);var pending=s.skillwork$pending();
        var worker=MiningFabric.smelting(l.method_8503());
        class_3222 actor=pending==null?null:l.method_8503().method_3760().method_14602(pending.owner());
        boolean admitted=worker!=null&&pending!=null&&actor!=null&&actor.field_13987==pending.connection()&&MiningFabric.player(l,actor)
            &&actual(l,f)&&noHopper(l,f.method_11016())&&recipe!=null&&recipe.comp_1932().equals(RECIPE)
            &&s.skillwork$ticket()==null&&s.skillwork$cleanRecipe()&&f.method_5438(2).method_7960()
            &&f.method_5438(0)==pending.raw()&&single(pending.raw(),Stock.RAW);
        boolean burned=original.getAsBoolean();
        if(burned){s.skillwork$pending(null);s.skillwork$fuel(null);clear(s);}
        if(burned&&admitted&&f.method_5438(0).method_7960()&&single(f.method_5438(2),Stock.IRON)){
            var t=new Smelting.Ticket(UUID.randomUUID(),pending.owner());
            if(worker.registerCook(bound(t,l,f),randomRoll())){
                s.skillwork$ticket(t);s.skillwork$physical(f.method_5438(2));f.method_5431();
            }
        }
        return burned;
    }
    private static int randomRoll(){return ThreadLocalRandom.current().nextInt(1000);}
    public static void vanillaXp(class_3218 w,int xp,int recipeCount,float rate){
        var frame=active.get();
        if(frame==null)return;
        if(frame.world!=w||xp<0||xp>1||recipeCount!=1||Float.compare(rate,.7f)!=0||frame.witnessed!=0)frame.invalid=true;
        else{frame.xp=xp;frame.witnessed++;}
    }
    public static void click(class_1703 m,int slot,int button,class_1713 type,class_1657 who,Runnable vanilla){
        if(!Smelting.ENABLED){vanilla.run();return;}
        var enclosing=active.get();
        if(enclosing!=null){enclosing.invalid=true;vanilla.run();return;}
        if(m.getClass()!=class_3858.class||who.getClass()!=class_3222.class){vanilla.run();return;}
        var p=(class_3222)who;var w=p.method_51469();var worker=MiningFabric.smelting(w.method_8503());
        if(worker==null||m!=p.field_7512||!MiningFabric.player(w,p)||!m.method_7597(p)
           ||!(((SmeltMenuAccess)m).skillwork$furnace() instanceof class_3866 f)
           ||!actual(w,f)||!noHopper(w,f.method_11016())){
            vanilla.run();return;
        }
        var s=state(f);var cursor=m.method_34255();
        if(button==0&&type==class_1713.field_7790&&slot==1&&f.method_5438(1).method_7960()&&single(cursor,Stock.COAL)
           &&f.method_5438(0).method_7960()&&f.method_5438(2).method_7960()&&s.skillwork$cleanRecipe()){
            vanilla.run();
            if(p.field_7512==m&&m.method_34255().method_7960()&&single(f.method_5438(1),Stock.COAL))
                s.skillwork$fuel(new FurnaceState.Fuel(p.method_5667(),p.field_13987,f.method_5438(1)));
            return;
        }
        if(button==0&&type==class_1713.field_7790&&slot==0&&f.method_5438(0).method_7960()&&single(cursor,Stock.RAW)
           &&f.method_5438(2).method_7960()&&s.skillwork$cleanRecipe()){
            var fuel=s.skillwork$fuel();
            vanilla.run();
            if(fuel!=null&&fuel.owner().equals(p.method_5667())&&fuel.connection()==p.field_13987&&f.method_5438(1)==fuel.item()
               &&single(fuel.item(),Stock.COAL)&&p.field_7512==m&&m.method_34255().method_7960()&&single(f.method_5438(0),Stock.RAW))
                s.skillwork$pending(new FurnaceState.Pending(p.method_5667(),p.field_13987,f.method_5438(0)));
            return;
        }
        var t=s.skillwork$ticket();
        if(button!=0||type!=class_1713.field_7794||slot!=2||t==null||!t.owner().equals(p.method_5667())||!cursor.method_7960()
           ||!plainOutput(f,s.skillwork$physical())||!s.skillwork$oneRecipe()||!f.method_5438(0).method_7960()){
            vanilla.run();return;
        }
        var inv=p.method_31548();
        int ingots=count(inv);
        var taking=new Taking(w,p,f);active.set(taking);
        try{vanilla.run();}finally{active.remove();}
        boolean physicallyGone=f.method_5438(2).method_7960();
        if(physicallyGone){clear(s);f.method_5431();}
        if(!physicallyGone||taking.invalid||taking.witnessed!=1||!s.skillwork$cleanRecipe()
           ||count(inv)!=ingots+1||p.field_7512!=m||p.field_13987!=taking.connection||!MiningFabric.player(w,p))return;
        worker.claimCook(bound(t,w,f),bonus->w.method_8503().execute(()->{
            if(MiningFabric.smelting(w.method_8503())!=worker||!MiningFabric.player(w,p)||p.field_7512!=m||p.field_13987!=taking.connection
               ||!actual(w,f)||!m.method_7597(p)||!noHopper(w,f.method_11016()))return;
            if(bonus.second()){
                boolean room=false;
                for(var i:inv.field_7547)if(i.method_7960()||(plain(i,Stock.IRON)&&i.method_7947()<i.method_7914())){room=true;break;}
                if(!room||!inv.method_7394(new class_1799(Stock.IRON)))return;
            }
            int extra=taking.xp*(bonus.multiplier()-1);
            if(extra>0)p.method_7255(extra);
        }));
    }
    private static int count(class_1661 inv){
        int sum=0;
        for(var x:inv.field_7547)if(plain(x,Stock.IRON))sum+=x.method_7947();
        return sum;
    }
    private SmeltObservation(){}
}
