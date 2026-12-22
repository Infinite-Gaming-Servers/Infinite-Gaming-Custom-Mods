// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(PersistentEntitySectionManager.class)
public interface TimberSectionAccess {
    @Accessor("sectionStorage") EntitySectionStorage<Entity> skillwork$sections();
}
