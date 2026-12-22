package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.SnowFormAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(ServerLevel.class)
abstract class SnowFormResultMixin {
    @WrapOperation(method="method_52370(Lnet/minecraft/class_2338;)V",remap=false,require=1,
      at=@At(value="INVOKE",target="Lnet/minecraft/class_3218;method_8501(Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;)Z",ordinal=2,remap=false))
    private boolean stockInitialLayer(ServerLevel level,BlockPos at,BlockState next,Operation<Boolean> original){
        var sample=SnowFormAudit.beforeSnow(level,at,next);
        boolean result=original.call(level,at,next);
        SnowFormAudit.afterSnow(sample,result);return result;
    }
}
