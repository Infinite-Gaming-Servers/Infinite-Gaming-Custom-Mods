package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.CropGrowthAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(CropBlock.class)
abstract class CropCommitMixin {
    @WrapOperation(method="method_9514(Lnet/minecraft/class_2680;Lnet/minecraft/class_3218;Lnet/minecraft/class_2338;Lnet/minecraft/class_5819;)V",remap=false,require=1,
      at=@At(value="INVOKE",target="Lnet/minecraft/class_3218;method_8652(Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;I)Z",remap=false))
    private boolean actualNaturalAgeAdvance(ServerLevel level,BlockPos at,BlockState next,int flags,Operation<Boolean> original){
        var sample=CropGrowthAudit.beforeWrite(this,level,at,next);
        boolean result=original.call(level,at,next,flags);
        CropGrowthAudit.afterWrite(sample,result);return result;
    }
}
