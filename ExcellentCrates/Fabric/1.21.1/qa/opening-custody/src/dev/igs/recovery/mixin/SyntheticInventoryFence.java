package dev.igs.recovery.mixin;

import dev.igs.recovery.MixedFreeze;
import net.minecraft.class_1661;
import net.minecraft.class_1799;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=class_1661.class,remap=false)
abstract class SyntheticInventoryFence {
    @Inject(method="method_5447(ILnet/minecraft/class_1799;)V",at=@At("HEAD"),cancellable=true,remap=false)
    private void igs$exactHeldSetter(int slot,class_1799 item,CallbackInfo ci){
        if(MixedFreeze.denySetter((class_1661)(Object)this,slot,item))ci.cancel();
    }
}
