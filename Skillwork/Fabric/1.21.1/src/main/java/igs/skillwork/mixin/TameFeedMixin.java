// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import igs.skillwork.TamingObservation;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(value={class_1451.class,class_1453.class},remap=false)
abstract class TameFeedMixin {
    @WrapMethod(method="method_5992(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)Lnet/minecraft/class_1269;",require=1,remap=false)
    private class_1269 skillwork$feed(class_1657 p,class_1268 hand,Operation<class_1269> vanilla){
        return TamingObservation.feed((class_1321)(Object)this,p,hand,()->vanilla.call(p,hand));
    }
}
