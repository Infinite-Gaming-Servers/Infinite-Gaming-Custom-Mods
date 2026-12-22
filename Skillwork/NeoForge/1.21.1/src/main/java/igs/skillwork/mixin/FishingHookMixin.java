// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import igs.skillwork.SkillworkNeo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Observe the actual item-spawn result, never modify fishing drops, rod damage or vanilla XP. */
@Mixin(FishingHook.class)
abstract class FishingHookMixin {
    @WrapOperation(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z",
            ordinal = 0), require = 1)
    private boolean skillworkObserveNativeCatch(Level level, Entity entity, Operation<Boolean> original) {
        boolean added = original.call(level, entity);
        if (added) SkillworkNeo.nativeFishAccepted((FishingHook)(Object)this, entity);
        return added;
    }
}
