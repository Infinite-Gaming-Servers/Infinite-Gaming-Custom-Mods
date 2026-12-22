package dev.igs.recovery.mixin;
import dev.igs.recovery.SyntheticOwner;
import net.minecraft.class_1657;
import net.minecraft.class_29;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=class_29.class,remap=false)
abstract class SyntheticWriteFence {
    @Inject(method="method_262(Lnet/minecraft/class_1657;)V",at=@At("HEAD"),cancellable=true,remap=false)
    private void igs$exactFixtureOwner(class_1657 p,CallbackInfo ci){
        if(SyntheticOwner.denyWrite((class_29)(Object)this,p))ci.cancel();
    }
}
