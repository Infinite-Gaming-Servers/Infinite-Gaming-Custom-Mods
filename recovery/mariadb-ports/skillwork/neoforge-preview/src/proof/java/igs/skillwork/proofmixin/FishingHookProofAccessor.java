// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.proofmixin;

import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FishingHook.class)
public interface FishingHookProofAccessor {
    @Accessor("nibble") void skillworkFixtureSetNibble(int value);
}
