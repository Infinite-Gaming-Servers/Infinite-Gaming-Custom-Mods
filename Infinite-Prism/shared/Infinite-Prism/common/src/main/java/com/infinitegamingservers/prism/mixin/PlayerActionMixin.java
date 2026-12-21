package com.infinitegamingservers.prism.mixin;

import com.infinitegamingservers.prism.AuditCapture;
import com.infinitegamingservers.prism.Prism;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ServerPlayerGameMode.class)
abstract class PlayerActionMixin {
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock")
    private boolean prismCaptureBreak(BlockPos pos, Operation<Boolean> original) {
        return AuditCapture.playerAction(player, () -> original.call(pos));
    }

    @WrapMethod(method = "useItemOn")
    private InteractionResult prismCaptureUseOn(ServerPlayer actor, Level level, ItemStack stack,
            InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        if (Prism.inspectWand(actor, level, stack, hand, hit)) return InteractionResult.CONSUME;
        return AuditCapture.playerAction(actor, () -> original.call(actor, level, stack, hand, hit));
    }

    @WrapMethod(method = "useItem")
    private InteractionResult prismCaptureUse(ServerPlayer actor, Level level, ItemStack stack,
            InteractionHand hand, Operation<InteractionResult> original) {
        return AuditCapture.playerAction(actor, () -> original.call(actor, level, stack, hand));
    }
}
