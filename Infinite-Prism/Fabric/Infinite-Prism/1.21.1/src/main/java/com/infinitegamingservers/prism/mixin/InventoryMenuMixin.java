package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.InventoryOpenAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.OptionalInt;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({BarrelBlock.class,ChestBlock.class})
abstract class InventoryMenuMixin {
    @WrapOperation(method="method_55766(Lnet/minecraft/class_2680;Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_1657;Lnet/minecraft/class_3965;)Lnet/minecraft/class_1269;",
        remap=false,require=1,at=@At(value="INVOKE",target="Lnet/minecraft/class_1657;method_17355(Lnet/minecraft/class_3908;)Ljava/util/OptionalInt;",remap=false))
    private OptionalInt prismOnlyOpenedStockMenu(Player actor,MenuProvider provider,Operation<OptionalInt> original){
        var t=InventoryOpenAudit.beforeMenu(this,actor,provider);
        var result=original.call(actor,provider);
        InventoryOpenAudit.afterMenu(t,result);
        return result;
    }
}
