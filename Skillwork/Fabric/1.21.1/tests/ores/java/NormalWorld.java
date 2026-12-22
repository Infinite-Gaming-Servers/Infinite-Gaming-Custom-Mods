// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.orefixture;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
/** Fixture only switches Flat GameTest to the existing Minecraft Normal preset; no ore injections. */
@Mixin(value=class_6306.class,remap=false)
abstract class NormalWorld {
    @ModifyArg(method="method_40377(Lnet/minecraft/class_1940;Lnet/minecraft/class_7237$class_7660;)Lnet/minecraft/class_7237$class_7661;",
        at=@At(value="INVOKE",target="Lnet/minecraft/class_2378;method_40290(Lnet/minecraft/class_5321;)Lnet/minecraft/class_6880$class_6883;",ordinal=0),
        require=1,remap=false,index=0)
    private static class_5321<class_7145> chooseVanillaNormal(class_5321<class_7145> flat){
        if(flat!=class_5317.field_25054)throw new IllegalStateException("Unexpected upstream GameTest generator");
        return class_5317.field_25050;
    }
}
