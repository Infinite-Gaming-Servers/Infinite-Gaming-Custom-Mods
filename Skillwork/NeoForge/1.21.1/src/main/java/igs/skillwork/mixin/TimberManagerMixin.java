// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import igs.skillwork.TimberHarvest;
import igs.skillwork.GigaGrip;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.level.BlockGetter;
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
    // This callsite is reached only after NeoForge's real RightClickItem veto and cooldown checks.
    @WrapOperation(method="useItem",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;"),require=1)
    private InteractionResultHolder<ItemStack> skillwork$use(ItemStack stack,Level w,Player p,InteractionHand hand,Operation<InteractionResultHolder<ItemStack>> original){
        var result=original.call(stack,w,p,hand);if(w==level&&p==player)GigaGrip.ready(level,player,stack,hand,result);return result;
    }
    @WrapOperation(method={"handleBlockBreakAction","incrementDestroyProgress"},at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"),require=3,allow=3)
    private float skillwork$speed(BlockState state,Player p,BlockGetter w,BlockPos x,Operation<Float> original){
        float normal=original.call(state,p,w,x);return w==level&&p==player?GigaGrip.speed(level,player,state,x,normal):normal;
    }
    @WrapMethod(method="destroyBlock")
    private boolean skillwork$break(BlockPos pos, Operation<Boolean> original) {
        return TimberHarvest.observe(level,player,pos,()->original.call(pos));
    }
    @WrapOperation(method="destroyBlock", at=@At(value="INVOKE", target="Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"), require=1)
    private void skillwork$drop(Block b,Level w,Player p,BlockPos x,BlockState s,BlockEntity e,ItemStack t,Operation<Void> original) {
        TimberHarvest.playerDrop(b,w,p,x,s,e,t,()->original.call(b,w,p,x,s,e,t));
    }
}
