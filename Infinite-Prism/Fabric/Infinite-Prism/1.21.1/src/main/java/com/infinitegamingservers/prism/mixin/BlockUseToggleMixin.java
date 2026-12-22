package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.BlockUseAudit;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({DoorBlock.class,TrapDoorBlock.class})
abstract class BlockUseToggleMixin {
    @WrapMethod(method="method_55766(Lnet/minecraft/class_2680;Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_1657;Lnet/minecraft/class_3965;)Lnet/minecraft/class_1269;",remap=false,require=1)
    private InteractionResult prismOnlyCompletedPlayerToggle(BlockState state,Level level,BlockPos hit,Player p,BlockHitResult contact,
            Operation<InteractionResult> original){
        var pending=BlockUseAudit.beforeToggle(this,state,level,hit,p);
        var result=original.call(state,level,hit,p,contact);
        BlockUseAudit.afterToggle(pending,result);
        return result;
    }
}
