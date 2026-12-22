// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import igs.skillwork.SmeltObservation;
import igs.skillwork.RepairObservation;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(value=class_1703.class,remap=false)
abstract class SmeltClickMixin {
    @WrapMethod(method="method_7593(IILnet/minecraft/class_1713;Lnet/minecraft/class_1657;)V",require=1,remap=false)
    private void skillwork$nativeClick(int slot,int button,class_1713 type,class_1657 who,Operation<Void> stock){
        var menu=(class_1703)(Object)this;
        RepairObservation.click(menu,slot,button,type,who,()->SmeltObservation.click(menu,slot,button,type,who,()->stock.call(slot,button,type,who)));
    }
}
