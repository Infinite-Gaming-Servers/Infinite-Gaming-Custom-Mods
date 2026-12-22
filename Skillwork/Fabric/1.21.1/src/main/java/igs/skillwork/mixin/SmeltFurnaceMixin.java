// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import igs.skillwork.*;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=class_2609.class,remap=false)
abstract class SmeltFurnaceMixin implements FurnaceState {
    @Shadow @Final private Object2IntOpenHashMap<class_2960> field_11986;
    @Unique private Fuel skillwork$fuel;
    @Unique private Pending skillwork$pending;
    @Unique private Smelting.Ticket skillwork$ticket;
    @Unique private class_1799 skillwork$physical;
    @Unique private static final String SKILLWORK_COOK_TAG="SkillworkCookV1";
    @Override public Fuel skillwork$fuel(){return skillwork$fuel;}
    @Override public void skillwork$fuel(Fuel f){skillwork$fuel=f;}
    @Override public Pending skillwork$pending(){return skillwork$pending;}
    @Override public void skillwork$pending(Pending p){skillwork$pending=p;}
    @Override public Smelting.Ticket skillwork$ticket(){return skillwork$ticket;}
    @Override public void skillwork$ticket(Smelting.Ticket t){skillwork$ticket=t;}
    @Override public class_1799 skillwork$physical(){return skillwork$physical;}
    @Override public void skillwork$physical(class_1799 i){skillwork$physical=i;}
    @Override public boolean skillwork$cleanRecipe(){return field_11986.isEmpty();}
    @Override public boolean skillwork$oneRecipe(){return field_11986.size()==1&&field_11986.getInt(SmeltObservation.recipe())==1;}

    @WrapOperation(method="method_31651(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;Lnet/minecraft/class_2609;)V",
        at=@At(value="INVOKE",target="Lnet/minecraft/class_2609;method_11203(Lnet/minecraft/class_5455;Lnet/minecraft/class_8786;Lnet/minecraft/class_2371;I)Z"),require=1,remap=false)
    private static boolean skillwork$stockCook(class_5455 registry,class_8786<?> recipe,class_2371<class_1799> items,int max,Operation<Boolean> stock,
                                                @Local(argsOnly=true) class_1937 level,@Local(argsOnly=true) class_2609 furnace){
        return SmeltObservation.cook(level,furnace,recipe,()->stock.call(registry,recipe,items,max));
    }

    @Inject(method="method_31651(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;Lnet/minecraft/class_2609;)V",
        at=@At("HEAD"),require=1,remap=false)
    private static void skillwork$tick(class_1937 level,class_2338 x,class_2680 state,class_2609 furnace,CallbackInfo cb){
        SmeltObservation.tick(level,furnace);
    }

    @Inject(method="method_11007(Lnet/minecraft/class_2487;Lnet/minecraft/class_7225$class_7874;)V",at=@At("RETURN"),require=1,remap=false)
    private void skillwork$saveCook(class_2487 tag,class_7225.class_7874 registry,CallbackInfo cb){
        if(skillwork$ticket!=null&&SmeltObservation.plainOutput((class_2609)(Object)this,skillwork$physical)&&skillwork$oneRecipe()){
            var sub=new class_2487();
            sub.method_25927("id",skillwork$ticket.event());sub.method_25927("owner",skillwork$ticket.owner());
            tag.method_10566(SKILLWORK_COOK_TAG,sub);
        }
    }
    @Inject(method="method_11014(Lnet/minecraft/class_2487;Lnet/minecraft/class_7225$class_7874;)V",at=@At("RETURN"),require=1,remap=false)
    private void skillwork$openCook(class_2487 tag,class_7225.class_7874 registry,CallbackInfo cb){
        skillwork$fuel=null;skillwork$pending=null;skillwork$ticket=null;skillwork$physical=null;
        if(!Smelting.ENABLED||!tag.method_10573(SKILLWORK_COOK_TAG,10)||!skillwork$oneRecipe())return;
        var f=(class_2609)(Object)this;
        var output=f.method_5438(2);var sub=tag.method_10562(SKILLWORK_COOK_TAG);
        if(!SmeltObservation.plainOutput(f,output)||!sub.method_25928("id")||!sub.method_25928("owner"))return;
        skillwork$ticket=new Smelting.Ticket(sub.method_25926("id"),sub.method_25926("owner"));skillwork$physical=output;
    }

    @WrapOperation(method="method_17760(Lnet/minecraft/class_3218;Lnet/minecraft/class_243;IF)V",
        at=@At(value="INVOKE",target="Lnet/minecraft/class_1303;method_31493(Lnet/minecraft/class_3218;Lnet/minecraft/class_243;I)V"),require=1,remap=false)
    private static void skillwork$vanillaXP(class_3218 w,class_243 where,int xp,Operation<Void> vanilla,
                                          @Local(argsOnly=true,ordinal=0) int recipeCount,@Local(argsOnly=true) float rate){
        vanilla.call(w,where,xp);
        SmeltObservation.vanillaXp(w,xp,recipeCount,rate);
    }
}
