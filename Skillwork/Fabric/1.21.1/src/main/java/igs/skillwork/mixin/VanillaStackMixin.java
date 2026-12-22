// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import igs.skillwork.MiningObservation;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value=class_2248.class,remap=false)
abstract class VanillaStackMixin {
    @WrapOperation(method="method_36993(Lnet/minecraft/class_1937;Ljava/util/function/Supplier;Lnet/minecraft/class_1799;)V",
        at=@At(value="INVOKE",target="Lnet/minecraft/class_1937;method_8649(Lnet/minecraft/class_1297;)Z"),
        require=1,remap=false)
    private static boolean skillwork$onlyStockSpawnCall(class_1937 w,class_1297 e,Operation<Boolean> nativeSpawn,class_1937 original,java.util.function.Supplier<class_1542> factory,class_1799 source){
        MiningObservation.offeredStack(w,e,source);
        boolean accepted=nativeSpawn.call(w,e);
        MiningObservation.vanillaStack(w,e,accepted);
        return accepted;
    }
}
