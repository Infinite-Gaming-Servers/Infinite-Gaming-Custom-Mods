// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.orefixture;
import igs.skillwork.OreGameTest;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=class_3222.class,remap=false)
abstract class ObserveReply {
    @Inject(method="method_43496(Lnet/minecraft/class_2561;)V",at=@At("HEAD"),require=1,remap=false)
    private void recordNativeReply(class_2561 text,CallbackInfo cb){OreGameTest.reply((class_3222)(Object)this,text.getString());}
}
