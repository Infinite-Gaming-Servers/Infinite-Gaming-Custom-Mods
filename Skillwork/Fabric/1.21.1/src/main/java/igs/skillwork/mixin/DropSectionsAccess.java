// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value=class_5579.class,remap=false)
public interface DropSectionsAccess {
 @Accessor(value="field_27265",remap=false) class_5573<class_1297> skillwork$sections();
}
