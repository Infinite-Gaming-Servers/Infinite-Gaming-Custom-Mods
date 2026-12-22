package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.SnowFadeAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.SnowLayerBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(SnowLayerBlock.class)
abstract class SnowFadeResultMixin {
    @WrapOperation(method="method_9514(Lnet/minecraft/class_2680;Lnet/minecraft/class_3218;Lnet/minecraft/class_2338;Lnet/minecraft/class_5819;)V",remap=false,require=1,
      at=@At(value="INVOKE",target="Lnet/minecraft/class_3218;method_8650(Lnet/minecraft/class_2338;Z)Z",remap=false))
    private boolean naturalSnowRemoval(ServerLevel l,BlockPos at,boolean moved,Operation<Boolean> original){
        var sample=SnowFadeAudit.beforeRemove(this,l,at,moved);
        boolean result=original.call(l,at,moved);
        SnowFadeAudit.afterRemove(sample,result);return result;
    }
}
