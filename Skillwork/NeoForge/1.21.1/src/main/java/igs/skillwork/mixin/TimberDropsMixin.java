// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import igs.skillwork.TimberHarvest;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
@Mixin(value=CommonHooks.class,remap=false)
abstract class TimberDropsMixin {
    @Inject(method="handleBlockDrops",at=@At("HEAD"),require=1)
    private static void skillwork$offered(ServerLevel w,BlockPos pos,BlockState state,BlockEntity be,
                 List<ItemEntity> drops,Entity breaker,ItemStack tool,CallbackInfo ci) {
        TimberHarvest.offered(w,pos,state,be,drops,breaker,tool);
    }
    @WrapOperation(method="handleBlockDrops",at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),require=1)
    private static boolean skillwork$added(ServerLevel level,Entity e,Operation<Boolean> original) {
        boolean result=original.call(level,e);
        TimberHarvest.added(level,e,result);
        return result;
    }
}
