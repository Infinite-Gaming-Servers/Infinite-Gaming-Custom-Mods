// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.*;

public final class TamingObservation {
    static final boolean ENABLED=MiningFabric.ENABLED&&"1".equals(System.getenv("SKILLWORK_TAMING_PREVIEW"));
    private static final ThreadLocal<Boolean> feeding=new ThreadLocal<>();
    private static final class Stock {
        static final class_1792 COD=item("cod"),SEEDS=item("wheat_seeds");
        private static class_1792 item(String id){return class_7923.field_41178.method_10223(class_2960.method_60654("minecraft:"+id));}
    }
    private static boolean stock(class_1321 mob){return mob.getClass()==class_1451.class||mob.getClass()==class_1453.class;}
    public static void natural(class_3218 w,class_1297 entity){
        if(ENABLED&&entity instanceof class_1321 mob&&stock(mob)&&!mob.method_6181()&&mob.method_6139()==null
            &&mob.method_37908()==w&&!mob.method_31481()&&ServerItemWitness.tameable(w,mob))
            ((TameOrigin)mob).skillwork$naturalId(mob.method_5667());
    }
    public static UUID receipt(UUID id){
        return UUID.nameUUIDFromBytes(("skillwork:tame:v1:"+id).getBytes(StandardCharsets.US_ASCII));
    }
    public static class_1269 feed(class_1321 mob,class_1657 who,class_1268 hand,Supplier<class_1269> vanilla){
        if(!ENABLED||feeding.get()!=null||who.getClass()!=class_3222.class||hand!=class_1268.field_5808||!stock(mob))
            return vanilla.get();
        var p=(class_3222)who;var w=p.method_51469();var id=mob.method_5667();
        var origin=((TameOrigin)mob).skillwork$naturalId();
        if(origin==null||!origin.equals(id)||mob.method_37908()!=w||!ServerItemWitness.tameable(w,mob)||mob.method_31481()
           ||mob.method_6181()||mob.method_6139()!=null||!MiningFabric.player(w,p)||!MiningFabric.taming(w.method_8503())
           ||p.method_5858(mob)>36)return vanilla.get();
        var food=p.method_5998(hand);int count=food.method_7947();var wanted=mob.getClass()==class_1451.class?Stock.COD:Stock.SEEDS;
        if(count<=0||count>64||!class_1799.method_31577(food,new class_1799(wanted)))return vanilla.get();
        var conn=p.field_13987;int slot=p.method_31548().field_7545;feeding.set(true);
        try{
            var result=vanilla.get();
            var held=p.method_5998(hand);
            boolean paid=food.method_7947()==count-1&&(count==1?held.method_7960():held==food);
            if(result.method_23665()&&paid&&p.field_13987==conn&&p.method_31548().field_7545==slot
               &&MiningFabric.player(w,p)&&ServerItemWitness.tameable(w,mob)&&mob.method_37908()==w&&!mob.method_31481()
               &&mob.method_6181()&&p.method_5667().equals(mob.method_6139())){
                ((TameOrigin)mob).skillwork$naturalId(null);
                MiningFabric.awardTaming(w,p,receipt(id),mob.getClass()==class_1451.class?500:1100);
            }
            return result;
        }finally{feeding.remove();}
    }
    private TamingObservation(){}
}
