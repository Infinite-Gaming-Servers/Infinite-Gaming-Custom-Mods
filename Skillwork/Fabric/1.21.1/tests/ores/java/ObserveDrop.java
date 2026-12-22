// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.orefixture;
import igs.skillwork.OreGameTest;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=class_3218.class,remap=false)
abstract class ObserveDrop {
    @Inject(method="method_8649(Lnet/minecraft/class_1297;)Z",at=@At("HEAD"),cancellable=true,require=1,remap=false)
    private void failOneNativeSpawn(class_1297 e,CallbackInfoReturnable<Boolean> cb){
        if(OreGameTest.refuse(e))cb.setReturnValue(false);
    }
    @Inject(method="method_8649(Lnet/minecraft/class_1297;)Z",at=@At("RETURN"),require=1,remap=false)
    private void recordActualNativeSpawn(class_1297 e,CallbackInfoReturnable<Boolean> cb){
        if(cb.getReturnValueZ())OreGameTest.accepted(e);
    }
}
