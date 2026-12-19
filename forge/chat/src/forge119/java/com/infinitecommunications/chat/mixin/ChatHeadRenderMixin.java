package com.infinitecommunications.chat.mixin;

import com.infinitecommunications.chat.client.ChatHeads;
import com.infinitecommunications.chat.tabs.ChatView;
import net.minecraft.client.gui.Font;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChatComponent.class)
abstract class ChatHeadRenderMixin {    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;drawShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/util/FormattedCharSequence;FFI)I"))
    private int infinite_communications_chat$drawHead(Font font, PoseStack graphics, FormattedCharSequence text, float x, float y,
                                                      int color) {
        String sender = ((ChatView) this).infinite_communications_chat$headFor(text);
        if (sender == null) {
            return font.drawShadow(graphics, text, x, y, color);
        }
        if (!sender.isEmpty()) {
            ChatHeads.draw(graphics, sender, (int) x, (int) y, color);
        }
        return font.drawShadow(graphics, text, x + ChatHeads.SPACE, y, color);
    }

}
