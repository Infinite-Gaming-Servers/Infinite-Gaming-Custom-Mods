package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.InventoryOpenAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class InventoryPacketMixin {
    @WrapOperation(method="method_12046(Lnet/minecraft/class_2885;)V",remap=false,require=1,
        at=@At(value="INVOKE",target="Lnet/minecraft/class_3225;method_14262(Lnet/minecraft/class_3222;Lnet/minecraft/class_1937;Lnet/minecraft/class_1799;Lnet/minecraft/class_1268;Lnet/minecraft/class_3965;)Lnet/minecraft/class_1269;",remap=false))
    private InteractionResult prismActualUse(ServerPlayerGameMode mode,ServerPlayer player,Level level,
          ItemStack item,InteractionHand hand,BlockHitResult hit,Operation<InteractionResult> original){
        var t=InventoryOpenAudit.beforePacket((ServerGamePacketListenerImpl)(Object)this,player,level,hand,hit);
        boolean ok=false;
        try{var result=original.call(mode,player,level,item,hand,hit);ok=true;return result;}
        finally{InventoryOpenAudit.afterPacket(t,ok);}
    }
}
