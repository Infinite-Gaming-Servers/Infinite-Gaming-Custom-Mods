// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value=class_4861.class,remap=false)
public interface RepairCombinerAccess {
    @Accessor(value="field_22481",remap=false) class_3914 skillwork$repairContext();
}
