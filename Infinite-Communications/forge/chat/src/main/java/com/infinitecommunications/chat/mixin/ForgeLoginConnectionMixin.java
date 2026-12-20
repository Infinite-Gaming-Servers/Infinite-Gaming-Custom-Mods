package com.infinitecommunications.chat.mixin;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
abstract class ForgeLoginConnectionMixin {
    @Unique
    private boolean infiniteCommunications$receivedLoginResponse;

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"))
    private void infiniteCommunications$markLoginResponse(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
        if (((Connection) (Object) this).getPacketListener() instanceof ClientHandshakePacketListenerImpl) {
            infiniteCommunications$receivedLoginResponse = true;
        }
    }

    @Inject(method = "doSendPacket", at = @At("RETURN"))
    private void infiniteCommunications$armLoginRead(Packet<?> packet, PacketSendListener listener,
                                                     ConnectionProtocol protocol, ConnectionProtocol previous,
                                                     CallbackInfo ci) {
        if (!(packet instanceof ServerboundHelloPacket)) {
            return;
        }
        Connection connection = (Connection) (Object) this;
        Channel channel = connection.channel();
        // Forge applies the read-mode change asynchronously when it switches to LOGIN.
        // Arm the socket after that task so the first login response can be read.
        channel.eventLoop().execute(() -> {
            if (!infiniteCommunications$receivedLoginResponse && channel.isActive()
                    && channel.attr(Connection.ATTRIBUTE_PROTOCOL).get() == ConnectionProtocol.LOGIN
                    && connection.getPacketListener() instanceof ClientHandshakePacketListenerImpl) {
                if (channel.config().isAutoRead()) {
                    channel.read();
                } else {
                    channel.config().setAutoRead(true);
                }
            }
        });
    }
}
