// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import igs.skillwork.TamingObservation;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(value=class_1948.class,remap=false)
abstract class TameNaturalSpawnMixin {
    @WrapOperation(method="method_24930(Lnet/minecraft/class_1311;Lnet/minecraft/class_3218;Lnet/minecraft/class_2791;Lnet/minecraft/class_2338;Lnet/minecraft/class_1948$class_5261;Lnet/minecraft/class_1948$class_5259;)V",
        at=@At(value="INVOKE",target="Lnet/minecraft/class_3218;method_30771(Lnet/minecraft/class_1297;)V"),require=1,remap=false)
    private static void skillwork$natural(class_3218 w,class_1297 e,Operation<Void> vanilla){
        vanilla.call(w,e);TamingObservation.natural(w,e);
    }
}
