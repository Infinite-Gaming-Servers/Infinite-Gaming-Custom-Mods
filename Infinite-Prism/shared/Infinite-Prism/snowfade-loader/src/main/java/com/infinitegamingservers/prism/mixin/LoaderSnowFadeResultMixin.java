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
abstract class LoaderSnowFadeResultMixin {
    // NeoForge uses official names; Forge production uses SRG. Require exactly one actual call.
    @WrapOperation(method={"randomTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V","m_213898_(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"},
      at={@At(value="INVOKE", target="Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z", remap=false),
          @At(value="INVOKE", target="Lnet/minecraft/server/level/ServerLevel;m_7471_(Lnet/minecraft/core/BlockPos;Z)Z", remap=false)},
      remap=false, require=1, allow=1)
    private boolean naturalSnowRemoval(ServerLevel l,BlockPos at,boolean moved,Operation<Boolean> original){
        var sample=SnowFadeAudit.beforeRemove(this,l,at,moved);
        boolean result=original.call(l,at,moved);
        SnowFadeAudit.afterRemove(sample,result);return result;
    }
}
