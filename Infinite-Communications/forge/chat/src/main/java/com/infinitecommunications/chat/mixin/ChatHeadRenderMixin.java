package com.infinitecommunications.chat.mixin;

import com.infinitecommunications.chat.client.ChatHeads;
import com.infinitecommunications.chat.tabs.ChatView;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChatComponent.class)
abstract class ChatHeadRenderMixin {    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I"))
    private int infinite_communications_chat$drawHead(GuiGraphics graphics, Font font, FormattedCharSequence text, int x, int y,
                                                      int color) {
        String sender = ((ChatView) this).infinite_communications_chat$headFor(text);
        if (sender == null) {
            return graphics.drawString(font, text, x, y, color);
        }
        if (!sender.isEmpty()) {
            ChatHeads.draw(graphics, sender, x, y, color);
        }
        return graphics.drawString(font, text, x + ChatHeads.SPACE, y, color);
    }

}
