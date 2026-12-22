// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import igs.skillwork.TimberHarvest;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(ServerPlayerGameMode.class)
abstract class TimberManagerMixin {
    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;
    @WrapMethod(method="destroyBlock")
    private boolean skillwork$break(BlockPos pos, Operation<Boolean> original) {
        return TimberHarvest.observe(level,player,pos,()->original.call(pos));
    }
    @WrapOperation(method="destroyBlock", at=@At(value="INVOKE", target="Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"), require=1)
    private void skillwork$drop(Block b,Level w,Player p,BlockPos x,BlockState s,BlockEntity e,ItemStack t,Operation<Void> original) {
        TimberHarvest.playerDrop(b,w,p,x,s,e,t,()->original.call(b,w,p,x,s,e,t));
    }
}
