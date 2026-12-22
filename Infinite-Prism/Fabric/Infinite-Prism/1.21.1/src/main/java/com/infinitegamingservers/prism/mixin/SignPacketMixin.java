package com.infinitegamingservers.prism.mixin;

import com.infinitegamingservers.prism.SignAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.server.network.FilteredText;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class SignPacketMixin {
    // Exact stock 1.21.1 intermediary listener and one vanilla update call.
    @WrapOperation(method="method_31282(Lnet/minecraft/class_2877;Ljava/util/List;)V",remap=false,require=1,
        at=@At(value="INVOKE",target="Lnet/minecraft/class_2625;method_49836(Lnet/minecraft/class_1657;ZLjava/util/List;)V",remap=false))
    private void prismCommittedSignMetadata(SignBlockEntity sign,Player player,boolean front,
            List<FilteredText> filtered,Operation<Void> original) {
        var token=SignAudit.before((ServerGamePacketListenerImpl)(Object)this,sign,player,front);
        original.call(sign,player,front,filtered);
        SignAudit.after(token);
    }
}
