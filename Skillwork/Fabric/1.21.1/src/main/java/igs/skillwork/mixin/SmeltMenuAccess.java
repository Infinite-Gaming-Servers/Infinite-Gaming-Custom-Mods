// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value=class_1720.class,remap=false)
public interface SmeltMenuAccess {
    @Accessor(value="field_7824",remap=false) class_1263 skillwork$furnace();
}
