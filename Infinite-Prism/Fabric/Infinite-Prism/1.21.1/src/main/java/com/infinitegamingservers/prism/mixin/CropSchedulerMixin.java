package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.CropGrowthAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(ServerLevel.class)
abstract class CropSchedulerMixin {
    @WrapOperation(method="method_18203(Lnet/minecraft/class_2818;I)V",remap=false,require=1,
      at=@At(value="INVOKE",target="Lnet/minecraft/class_2680;method_26199(Lnet/minecraft/class_3218;Lnet/minecraft/class_2338;Lnet/minecraft/class_5819;)V",remap=false))
    private void stockChosenCrop(BlockState state,ServerLevel level,BlockPos at,RandomSource random,Operation<Void> original){
        var proof=CropGrowthAudit.startTick(state,level,at);
        boolean ok=false;try{original.call(state,level,at,random);ok=true;}
        finally{CropGrowthAudit.endTick(proof,ok);}
    }
}
