package com.infinitegamingservers.progression.mixin;

import com.infinitegamingservers.progression.PackDelivery;
import net.minecraft.network.protocol.game.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ResourcePackResponseMixin {
    @Inject(method = "handleResourcePackResponse", at = @At("RETURN"))
    private void progression$recordPackState(ServerboundResourcePackPacket packet, CallbackInfo callback) {
        PackDelivery.record((ServerGamePacketListenerImpl) (Object) this, packet.getAction());
    }
}
