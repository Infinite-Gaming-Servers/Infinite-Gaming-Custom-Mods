package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.BucketAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(BucketItem.class)
abstract class BucketNativeMixin{
    @WrapOperation(method="method_7836(Lnet/minecraft/class_1937;Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)Lnet/minecraft/class_1271;",remap=false,require=1,
      at=@At(value="INVOKE",target="Lnet/minecraft/class_2263;method_9700(Lnet/minecraft/class_1657;Lnet/minecraft/class_1936;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;)Lnet/minecraft/class_1799;",remap=false))
    private ItemStack exactPickup(BucketPickup pickup,Player player,LevelAccessor level,BlockPos pos,BlockState state,Operation<ItemStack> original){
        var proof=BucketAudit.beforeFill((BucketItem)(Object)this,pickup,player,level,pos,state);
        var result=original.call(pickup,player,level,pos,state);
        BucketAudit.afterFill(proof,result);return result;
    }
    @WrapOperation(method="method_7836(Lnet/minecraft/class_1937;Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)Lnet/minecraft/class_1271;",remap=false,require=1,
      at=@At(value="INVOKE",target="Lnet/minecraft/class_1755;method_7731(Lnet/minecraft/class_1657;Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_3965;)Z",remap=false))
    private boolean exactEmpty(BucketItem item,Player player,Level level,BlockPos at,BlockHitResult hit,Operation<Boolean> original){
        var proof=BucketAudit.beforeEmpty(item,player,level,at,hit);
        var result=original.call(item,player,level,at,hit);
        BucketAudit.afterEmpty(proof,result);return result;
    }
}
