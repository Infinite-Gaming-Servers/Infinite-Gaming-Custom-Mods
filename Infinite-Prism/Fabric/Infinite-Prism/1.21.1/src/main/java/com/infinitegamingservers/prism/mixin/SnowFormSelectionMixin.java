package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.SnowFormAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(ServerLevel.class)
abstract class SnowFormSelectionMixin {
    @WrapOperation(method="method_18203(Lnet/minecraft/class_2818;I)V",remap=false,require=1,
      at=@At(value="INVOKE",target="Lnet/minecraft/class_3218;method_52370(Lnet/minecraft/class_2338;)V",remap=false))
    private void stockClimateSelection(ServerLevel level,BlockPos column,Operation<Void> original){
        var sample=SnowFormAudit.selected(level,column);
        boolean ok=false;try{original.call(level,column);ok=true;}finally{SnowFormAudit.ended(sample,ok);}
    }
}
