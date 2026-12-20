package com.infinitecommunications.bridge.mixin;

import com.infinitecommunications.bridge.Bridge;
import com.infinitecommunications.bridge.minecraft.GameEvents;
import com.infinitecommunications.bridge.share.Shares;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.infinitecommunications.bridge.tabs.TabsProtocol;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.matthiesen.relpchatprefix.common.ReLPChatPrefix", remap = false)
public abstract class ReLpChatPrefixMixin {
    @WrapOperation(method = "onServerChat", at = @At(value = "INVOKE",
            target = "Ldev/matthiesen/matthiesen_core/common/utility/chat/ServerMessagingUtil;sendToAllAndConsole(Lnet/minecraft/network/chat/Component;)V"),
            require = 0)
    private void infinite_communications_bridge$broadcast(Component line, Operation<Void> original,
                                        @Local ServerPlayer author, @Local(ordinal = 0) String rawText) {
        Bridge bridge = Bridge.get();
        if (bridge == null) {
            original.call(line);
            return;
        }

        Component cleaned = bridge.moderation().clean(author, Shares.apply(line, author));
        String sender = author.getGameProfile().getName();
        for (ServerPlayer recipient : bridge.server().getPlayerList().getPlayers()) {
            ChatTabs.deliver(recipient, TabsProtocol.CHANNEL_LOCAL, "", sender, cleaned);
        }
        bridge.server().sendSystemMessage(cleaned);
        GameEvents.relayChat(bridge, author, rawText, Component.literal(rawText), Optional.of(cleaned));
    }
}
