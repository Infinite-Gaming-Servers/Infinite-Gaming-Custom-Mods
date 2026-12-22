// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value=class_3218.class,remap=false)
public interface DropManagerAccess {
 @Accessor(value="field_26935",remap=false) class_5579<class_1297> skillwork$entities();
}
