// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import igs.skillwork.MiningObservation;
import igs.skillwork.GigaObservation;
import igs.skillwork.RepairObservation;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value=class_3225.class,remap=false)
abstract class BreakWitnessMixin {
    @Shadow protected class_3218 field_14007;
    @Shadow @Final protected class_3222 field_14008;

    @WrapMethod(method="method_14266(Lnet/minecraft/class_2338;)Z",require=1,remap=false)
    private boolean skillwork$break(class_2338 x,Operation<Boolean> original){
        return RepairObservation.mined(field_14007,field_14008,x,
            ()->MiningObservation.observedBreak(field_14007,field_14008,x,()->original.call(x)));
    }


    @WrapMethod(method="method_14256",require=1,remap=false)
    private class_1269 skillwork$raise(class_3222 p,class_1937 w,class_1799 stack,class_1268 hand,Operation<class_1269> vanilla){
        var result=vanilla.call(p,w,stack,hand);
        if(w==field_14007&&p==field_14008)GigaObservation.ready(field_14007,p,stack,hand,result);
        return result;
    }

    @WrapOperation(method={"method_14263","method_21716"},at=@At(value="INVOKE",
        target="Lnet/minecraft/class_2680;method_26165(Lnet/minecraft/class_1657;Lnet/minecraft/class_1922;Lnet/minecraft/class_2338;)F"),
        require=3,remap=false)
    private float skillwork$scopedDirtSpeed(class_2680 state,class_1657 p,class_1922 w,class_2338 x,Operation<Float> vanilla){
        float normal=vanilla.call(state,p,w,x);
        return w==field_14007&&p==field_14008?GigaObservation.speed(field_14007,field_14008,state,x,normal):normal;
    }

    @WrapOperation(method="method_14266(Lnet/minecraft/class_2338;)Z",at=@At(value="INVOKE",
        target="Lnet/minecraft/class_2248;method_9556(Lnet/minecraft/class_1937;Lnet/minecraft/class_1657;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;Lnet/minecraft/class_2586;Lnet/minecraft/class_1799;)V"),
        require=1,remap=false)
    private void skillwork$actualDropPipeline(class_2248 b,class_1937 w,class_1657 p,class_2338 x,
        class_2680 s,class_2586 e,class_1799 t,Operation<Void> vanilla){
        MiningObservation.nativeAfter(b,w,p,x,s,e,t,()->vanilla.call(b,w,p,x,s,e,t));
    }
}
