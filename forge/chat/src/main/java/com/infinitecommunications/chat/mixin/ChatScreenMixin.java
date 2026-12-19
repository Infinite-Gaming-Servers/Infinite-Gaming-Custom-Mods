package com.infinitecommunications.chat.mixin;

import com.infinitecommunications.chat.client.Drafts;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Message ou commande envoye depuis le chat : son brouillon n'a plus lieu d'etre. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {

    @Inject(method = "handleChatInput", at = @At("HEAD"))
    private void infinite_communications_chat$sent(String message, boolean addToRecentChat, CallbackInfoReturnable<Boolean> ci) {
        Drafts.markSent();
    }
}
