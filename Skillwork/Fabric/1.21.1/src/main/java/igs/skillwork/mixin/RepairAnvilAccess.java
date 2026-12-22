// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import net.minecraft.class_1706;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value=class_1706.class,remap=false)
public interface RepairAnvilAccess {
    @Accessor(value="field_7774",remap=false) String skillwork$rename();
}
