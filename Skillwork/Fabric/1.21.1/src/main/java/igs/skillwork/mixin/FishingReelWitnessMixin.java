// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import igs.skillwork.FishingCastWitness;
import igs.skillwork.FishingObservation;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value=class_1536.class,remap=false)
abstract class FishingReelWitnessMixin implements FishingCastWitness {
    @Unique private FishingObservation.Cast skillwork$cast;
    @Unique private boolean skillwork$used;
    @Override public void skillwork$actualCast(FishingObservation.Cast cast){
        if(!skillwork$used&&skillwork$cast==null)skillwork$cast=cast;
    }
    @Override public FishingObservation.Cast skillwork$takeCast(){
        var previous=skillwork$cast;
        skillwork$cast=null;skillwork$used=true;
        return previous;
    }

    @WrapMethod(method="method_6957(Lnet/minecraft/class_1799;)I",require=1,remap=false)
    private int skillwork$realReel(class_1799 t,Operation<Integer> vanilla){
        return FishingObservation.stockReel((class_1536)(Object)this,t,()->vanilla.call(t));
    }
    @WrapOperation(method="method_6957(Lnet/minecraft/class_1799;)I",at=@At(value="INVOKE",
        target="Lnet/minecraft/class_1937;method_8649(Lnet/minecraft/class_1297;)Z",ordinal=0),require=1,remap=false)
    private boolean skillwork$realLootOnly(class_1937 w,class_1297 loot,Operation<Boolean> vanilla){
        boolean answer=vanilla.call(w,loot);
        FishingObservation.stockCatchSpawn(w,loot,answer);
        return answer;
    }
}
