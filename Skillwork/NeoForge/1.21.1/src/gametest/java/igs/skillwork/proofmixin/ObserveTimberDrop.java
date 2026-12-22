// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.proofmixin;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(ServerLevel.class)
abstract class ObserveTimberDrop {
    @Inject(method="addFreshEntity",at=@At("RETURN"),require=1)
    private void observed(Entity entity,CallbackInfoReturnable<Boolean> cb){
        if(entity instanceof ItemEntity i && cb.getReturnValueZ())igs.skillwork.TimberNativeProof.recorded(i);
    }
}
