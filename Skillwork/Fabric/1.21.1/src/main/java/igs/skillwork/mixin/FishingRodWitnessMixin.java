// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import igs.skillwork.FishingObservation;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value=class_1787.class,remap=false)
abstract class FishingRodWitnessMixin {
    @WrapMethod(method="method_7836(Lnet/minecraft/class_1937;Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)Lnet/minecraft/class_1271;",require=1,remap=false)
    private class_1271<class_1799> skillwork$realRod(class_1937 w,class_1657 p,class_1268 hand,Operation<class_1271<class_1799>> vanilla){
        return FishingObservation.stockRodUse(w,p,hand,()->vanilla.call(w,p,hand));
    }
    @WrapOperation(method="method_7836(Lnet/minecraft/class_1937;Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)Lnet/minecraft/class_1271;",
        at=@At(value="INVOKE",target="Lnet/minecraft/class_1937;method_8649(Lnet/minecraft/class_1297;)Z"),
        require=1,remap=false)
    private boolean skillwork$realCast(class_1937 w,class_1297 hook,Operation<Boolean> nativeSpawn){
        boolean answer=nativeSpawn.call(w,hook);
        FishingObservation.stockCastSpawn(w,hook,answer);
        return answer;
    }
}
