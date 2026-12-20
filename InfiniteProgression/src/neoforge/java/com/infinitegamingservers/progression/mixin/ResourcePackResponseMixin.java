package com.infinitegamingservers.progression.mixin;

import com.infinitegamingservers.progression.PackDelivery;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class ResourcePackResponseMixin {
    @Shadow @Final protected Connection connection;

    @Shadow public abstract void disconnect(net.minecraft.network.chat.Component reason);

    @Inject(method = "handleResourcePackResponse", at = @At("RETURN"))
    private void progression$recordPackState(ServerboundResourcePackPacket packet, CallbackInfo callback) {
        if (PackDelivery.record(connection, packet)) {
            disconnect(net.minecraft.network.chat.Component.literal("IGS Resources must load to join this server."));
        }
    }
}
