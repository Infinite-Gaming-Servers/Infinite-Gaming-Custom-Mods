// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.*;

/** Own native accepted rod cast plus stock accepted catch, never a death, pickup, or inventory callback. */
public final class FishingObservation {
    static final boolean ENABLED=MiningFabric.ENABLED&&"1".equals(System.getenv("SKILLWORK_FISHING_PREVIEW"));
    private static final ThreadLocal<Rod> rodFrame=new ThreadLocal<>();
    private static final ThreadLocal<Reel> lootFrame=new ThreadLocal<>();

    public record Cast(class_3218 world,class_3222 player,Object connection,class_1799 item,int slot,UUID hook){}
    private record Rod(class_3218 world,class_3222 player,Object connection,class_1799 item,int slot){}
    private static final class Reel {
        final Cast origin;final class_1536 bobber;final class_2338 pos;
        boolean uncertain;int amount,accepted;
        Reel(Cast origin,class_1536 bobber){this.origin=origin;this.bobber=bobber;pos=bobber.method_24515().method_10062();}
    }
    private static final class Stock {
        static final class_1792 ROD=item("fishing_rod"), COD=item("cod"), SALMON=item("salmon"),
            TROPICAL=item("tropical_fish"), PUFFER=item("pufferfish");
        static final class_2248 WATER=class_7923.field_41175.method_10223(class_2960.method_60654("minecraft:water"));
        private static class_1792 item(String s){return class_7923.field_41178.method_10223(class_2960.method_60654("minecraft:"+s));}
    }

    private static boolean plainRod(class_1799 x){
        if(x==null||x.method_7960()||x.method_7909()!=Stock.ROD||x.method_7947()!=1
           ||x.method_7936()!=64||x.method_7919()<0||x.method_7919()>=64)return false;
        var plain=new class_1799(Stock.ROD);plain.method_7974(x.method_7919());return class_1799.method_31577(plain,x);
    }
    private static int fishXp(class_1799 item){
        if(item==null||item.method_7960()||item.method_7947()!=1)return 0;
        var key=item.method_7909();
        if(key!=Stock.COD&&key!=Stock.SALMON&&key!=Stock.TROPICAL&&key!=Stock.PUFFER)return 0;
        if(!class_1799.method_31577(new class_1799(key),item))return 0;
        if(key==Stock.COD)return 100;
        if(key==Stock.SALMON)return 600;
        return key==Stock.TROPICAL?10000:2400;
    }

    public static UUID receipt(UUID id){
        return UUID.nameUUIDFromBytes(("skillwork:fish:v1:"+id).getBytes(StandardCharsets.UTF_8));
    }

    public static <T> T stockRodUse(class_1937 w,class_1657 user,class_1268 hand,Supplier<T> vanilla){
        if(!ENABLED)return vanilla.get();
        var saved=rodFrame.get();
        if(lootFrame.get()!=null)lootFrame.get().uncertain=true; // Ambiguous recursive rod interactions never award.
        Rod r=null;
        if(saved==null&&hand==class_1268.field_5808&&w instanceof class_3218 l&&user instanceof class_3222 p
           &&MiningFabric.player(l,p)&&plainRod(p.method_6047()))
            r=new Rod(l,p,p.field_13987,p.method_6047(),p.method_31548().field_7545);
        rodFrame.set(r);
        try{return vanilla.get();}finally{if(saved==null)rodFrame.remove();else rodFrame.set(saved);}
    }

    private static boolean owner(Rod r){
        var p=r.player;
        return MiningFabric.player(r.world,p)&&p.field_13987==r.connection&&p.method_31548().field_7545==r.slot
            &&p.method_6047()==r.item&&plainRod(r.item);
    }

    public static void stockCastSpawn(class_1937 w,class_1297 entity,boolean accepted){
        if(!ENABLED||!accepted)return;
        var r=rodFrame.get();
        if(r==null||r.world!=w||!owner(r)||!(entity instanceof class_1536 hook)||r.player.field_7513!=hook
           ||hook.method_6947()!=r.player||!ServerItemWitness.bobber(r.world,hook))return;
        ((FishingCastWitness)hook).skillwork$actualCast(new Cast(r.world,r.player,r.connection,r.item,r.slot,hook.method_5667()));
    }

    private static Reel capture(class_1536 hook,class_1799 stock){
        var r=rodFrame.get();
        if(r==null||stock!=r.item||!owner(r)||hook.method_37908()!=r.world
           ||hook.method_6947()!=r.player||hook!=r.player.field_7513||!ServerItemWitness.bobber(r.world,hook))return null;
        var c=((FishingCastWitness)hook).skillwork$takeCast();
        if(c==null||c.world!=r.world||c.player!=r.player||c.connection!=r.connection||c.item!=r.item||c.slot!=r.slot
            ||!c.hook.equals(hook.method_5667()))return null;
        var pos=hook.method_24515();
        if(MiningObservation.loadedChunk(r.world,pos)==null||
            (r.world.method_8320(pos).method_26204()!=Stock.WATER&&r.world.method_8320(pos.method_10074()).method_26204()!=Stock.WATER))return null;
        double x=hook.method_23317()-r.player.method_23317(),y=hook.method_23318()-r.player.method_23318(),z=hook.method_23321()-r.player.method_23321();
        return x*x+y*y+z*z<=1024?new Reel(c,hook):null;
    }

    public static int stockReel(class_1536 hook,class_1799 stock,IntSupplier vanilla){
        if(!ENABLED)return vanilla.getAsInt();
        var saved=lootFrame.get();if(saved!=null)saved.uncertain=true;
        var f=saved==null?capture(hook,stock):null;
        lootFrame.set(f);
        try{
            int damage=vanilla.getAsInt();
            if(f!=null&&!f.uncertain&&f.accepted==1&&damage==1&&hook.method_31481()){
                var c=f.origin;var r=rodFrame.get();
                if(r!=null&&r.player==c.player&&r.connection==c.connection&&r.item==stock&&owner(r)
                   &&c.player.field_7513==null&&c.hook.equals(hook.method_5667()))
                    MiningFabric.awardFishing(c.world,c.player,receipt(c.hook),f.amount);
            }
            return damage;
        }finally{if(saved==null)lootFrame.remove();else lootFrame.set(saved);}
    }

    public static void stockCatchSpawn(class_1937 w,class_1297 e,boolean accepted){
        if(!ENABLED)return;
        var f=lootFrame.get();
        if(f==null)return;
        // This is only the pinned item-spawn call, not the vanilla XP-orb call or a general entity event.
        if(!accepted||f.bobber.method_31481()||f.origin.world!=w||!(e instanceof class_1542 item)
            ||!f.pos.equals(item.method_24515())||!ServerItemWitness.registered(f.origin.world,item)){
            f.uncertain=true;return;
        }
        int xp=fishXp(item.method_6983());
        if(xp<=0||f.accepted!=0)f.uncertain=true;
        else{f.accepted=1;f.amount=xp;}
    }
    private FishingObservation(){}
}
