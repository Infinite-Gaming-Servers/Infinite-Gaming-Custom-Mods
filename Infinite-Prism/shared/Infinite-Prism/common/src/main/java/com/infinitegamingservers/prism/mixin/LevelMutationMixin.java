package com.infinitegamingservers.prism.mixin;

import com.infinitegamingservers.prism.AuditCapture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class LevelMutationMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
        at = @At("HEAD"))
    private void prismCapturePreviousState(BlockPos pos, BlockState state, int flags,
            int depth, CallbackInfoReturnable<Boolean> callback) {
        if ((Object) this instanceof ServerLevel level) AuditCapture.beforeSet(level, pos);
    }
}
