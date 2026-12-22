// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value=class_1714.class,remap=false)
public interface RepairCraftAccess {
    @Accessor(value="field_7799",remap=false) class_3914 skillwork$craftContext();
}
