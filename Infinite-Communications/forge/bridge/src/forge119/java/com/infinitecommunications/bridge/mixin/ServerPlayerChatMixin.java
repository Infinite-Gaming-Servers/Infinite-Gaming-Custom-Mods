package com.infinitecommunications.bridge.mixin;

import com.infinitecommunications.bridge.Bridge;
import com.infinitecommunications.bridge.chat.Replies;
import com.infinitecommunications.bridge.config.BridgeConfig;
import com.infinitecommunications.bridge.compat.LuckPermsHook;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.infinitecommunications.bridge.tabs.TabsProtocol;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FilterMask;
import net.minecraft.network.chat.OutgoingPlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Messages de joueurs (chat sans LPC, /msg, messages d'equipe) : pour les joueurs equipes d'Infinite Communications Chat, ils
 * partent avec leur canal. L'etiquette est posee avant la creation du paquet reseau, donc avant que
 * No Chat Reports ne transforme ces messages en messages systeme : sans elle, un /msg arriverait chez le
 * client comme une simple annonce.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerChatMixin {

    @Shadow
    public abstract boolean acceptsChatMessages();

    /** Diffusion d'un message d'equipe FTB Teams : la ligne part dans l'onglet Equipe d'Infinite Communications Chat. */
    @Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"), cancellable = true)
    private void infinite_communications_bridge$tagTeamLine(Component message, boolean overlay, CallbackInfo ci) {
        if (!overlay && ChatTabs.tagTeamLine((ServerPlayer) (Object) this, message)) {
            ci.cancel();
        }
    }

    @Inject(method = "sendChatMessage", at = @At("HEAD"), cancellable = true)
    private void infinite_communications_bridge$tagPlayerChat(OutgoingPlayerChatMessage message, boolean filtered, ChatType.Bound boundType,
                                             CallbackInfo ci) {
        // Le drapeau suit aussi le filtre de grossieretes du compte Microsoft, meme sans filtre sur le serveur :
        // on ne laisse la main a Minecraft que si le message a vraiment ete filtre.
        var signed = message instanceof OutgoingAccessor tracked ? tracked.ic$getMessage()
                : message instanceof UntrackedAccessor untracked ? untracked.ic$getMessage() : null;
        boolean reallyFiltered = filtered && (signed == null || !FilterMask.PASS_THROUGH.equals(signed.filterMask()));
        if (reallyFiltered || !acceptsChatMessages()) {
            return;
        }
        ServerPlayer self = (ServerPlayer) (Object) this;
        var type = self.server.registryAccess().registryOrThrow(Registry.CHAT_TYPE_REGISTRY).getResourceKey(boundType.chatType()).orElse(null);
        boolean isPrivate = type == ChatType.MSG_COMMAND_INCOMING || type == ChatType.MSG_COMMAND_OUTGOING
                || type == ChatType.TEAM_MSG_COMMAND_INCOMING || type == ChatType.TEAM_MSG_COMMAND_OUTGOING;
        String channel = isPrivate ? TabsProtocol.CHANNEL_PRIVATE : TabsProtocol.CHANNEL_LOCAL;
        // Correspondant : celui a qui on ecrit (message sortant), sinon celui qui ecrit.
        String partner = "";
        if (isPrivate) {
            partner = ChatTabs.realName(self.server,
                    boundType.targetName() == null ? boundType.name().getString() : boundType.targetName().getString());
        }
        // Auteur : soi-meme pour un message prive sortant, sinon celui dont le pseudo accompagne le message.
        String sender = boundType.targetName() != null ? self.getGameProfile().getName()
                : ChatTabs.realName(self.server, boundType.name().getString());
        if (isPrivate) {
            Replies.remember(self, partner);
        }
        ServerPlayer author = self.server.getPlayerList().getPlayerByName(sender);
        Component line = author != null && type == ChatType.CHAT
                ? LuckPermsHook.publicChat(author, message.serverContent())
                : infinite_communications_bridge$rankName(boundType, author).decorate(message.serverContent());
        if (type == ChatType.MSG_COMMAND_INCOMING && author != null) {
            line = Component.translatable("commands.message.display.incoming",
                    com.infinitecommunications.bridge.chat.Nicknames.display(author), message.serverContent())
                    .withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC);
        } else if (type == ChatType.MSG_COMMAND_OUTGOING) {
            ServerPlayer recipient = self.server.getPlayerList().getPlayerByName(partner);
            if (recipient != null) {
                line = Component.translatable("commands.message.display.outgoing",
                        com.infinitecommunications.bridge.chat.Nicknames.display(recipient), message.serverContent())
                        .withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC);
            }
        }
        Bridge bridge = Bridge.get();
        if (bridge != null) {
            line = bridge.moderation().clean(author, line);
        }
        if (ChatTabs.send(self, channel, partner, sender, line)) {
            ci.cancel();
        } else if (BridgeConfig.CHAT_NO_REPORTS.get()) {
            // Sans Infinite Communications Chat aussi : un message systeme ne porte pas de signature, il ne peut pas etre signale.
            self.sendSystemMessage(line);
            ci.cancel();
        }
    }

    @ModifyArg(method = "sendChatMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/OutgoingPlayerChatMessage;sendToPlayer(Lnet/minecraft/server/level/ServerPlayer;ZLnet/minecraft/network/chat/ChatType$Bound;)V"),
            index = 2)
    private ChatType.Bound infinite_communications_bridge$rankSignedChat(ChatType.Bound boundType) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        String sender = ChatTabs.realName(self.server, boundType.name().getString());
        return infinite_communications_bridge$rankName(boundType, self.server.getPlayerList().getPlayerByName(sender));
    }

    private static ChatType.Bound infinite_communications_bridge$rankName(ChatType.Bound boundType, ServerPlayer author) {
        if (author != null && boundType.chatType() == author.server.registryAccess().registryOrThrow(Registry.CHAT_TYPE_REGISTRY).get(ChatType.CHAT)) {
            var rank = LuckPermsHook.rank(author.getUUID());
            if (!rank.isEmpty()) {
                return new ChatType.Bound(boundType.chatType(), rank.decorate(boundType.name()), boundType.targetName());
            }
        }
        return boundType;
    }
}
