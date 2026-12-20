package com.infinitecommunications.chat.mixin;

import com.infinitecommunications.chat.client.Drafts;
import com.infinitecommunications.chat.client.ChatTheme;
import com.infinitecommunications.chat.client.TabBar;
import com.infinitecommunications.chat.client.Ui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Message ou commande envoye depuis le chat : son brouillon n'a plus lieu d'etre. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {

    @ModifyConstant(method = "init", constant = @Constant(intValue = 12, ordinal = 0))
    private int infinite_communications_chat$inputBottom(int bottom) {
        return bottom + TabBar.lift();
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V", ordinal = 0))
    private void infinite_communications_chat$composer(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
        ChatTheme theme = ChatTheme.current();
        var input = ((ChatScreenAccessor) this).infinite_communications_chat$input();
        boolean command = input.getValue().startsWith("/");
        int border = command ? theme.secondary : theme.tabColor(com.infinitecommunications.chat.tabs.TabState.active().kind());
        input.setTextColor(theme.isLight() ? 0xFFF4F6FE : theme.strong);
        int width = TabBar.composerWidth(input, left, right);
        Ui.surface(graphics, left, top - 1 - TabBar.lift(), width, bottom - top + 1, theme.isLight() ? 0xFF101625 : theme.field, border);
    }

    @Inject(method = "handleChatInput", at = @At("HEAD"))
    private void infinite_communications_chat$sent(String message, boolean addToRecentChat, CallbackInfo ci) {
        Drafts.markSent();
    }
}
