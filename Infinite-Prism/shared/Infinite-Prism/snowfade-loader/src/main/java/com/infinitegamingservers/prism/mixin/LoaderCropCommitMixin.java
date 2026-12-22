package com.infinitegamingservers.prism.mixin;

import com.infinitegamingservers.prism.CropGrowthAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Observe only CropBlock's successful setter during the matching stock scheduler selection. */
@Mixin(CropBlock.class)
abstract class LoaderCropCommitMixin {
    @WrapOperation(method={
        "randomTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V",
        "m_213898_(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"
    }, at={
        @At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z",remap=false),
        @At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;m_7731_(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z",remap=false)
    }, remap=false,require=1,allow=1)
    private boolean committedCropAge(ServerLevel level,BlockPos at,BlockState next,int flags,Operation<Boolean> original){
        var sample=CropGrowthAudit.beforeWrite(this,level,at,next);
        boolean accepted=original.call(level,at,next,flags);
        CropGrowthAudit.afterWrite(sample,accepted);
        return accepted;
    }
}
