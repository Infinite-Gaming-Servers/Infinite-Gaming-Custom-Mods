package com.infinitecommunications.chat.client;

import java.util.List;

import com.infinitecommunications.chat.tabs.ChatView;
import com.infinitecommunications.chat.tabs.TabState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Elements ajoutes au chat ouvert : le bandeau des messages epingles en haut, et le bouton "nouveaux messages"
 * en bas quand le joueur a remonte le chat.
 */
public final class ChatOverlay {


    /** Position du bouton "nouveaux messages" au dernier affichage ; largeur 0 : pas de bouton. */
    private static int buttonX;
    private static int buttonY;
    private static int buttonWidth;

    private ChatOverlay() {
    }

    public static void render(GuiGraphics graphics, int screenHeight, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        ChatComponent chat = mc.gui.getChat();
        Font font = mc.font;
        double scale = chat.getScale();
        int chatWidth = (int) Math.ceil(chat.getWidth() * scale) + 8;
        renderPins(graphics, font, chat, scale, chatWidth, screenHeight);

        buttonWidth = 0;
        ChatView view = (ChatView) chat;
        if (!view.infinite_communications_chat$scrolledUp()) {
            return;
        }
        int unseen = view.infinite_communications_chat$unseen();
        Component label = unseen > 0
                ? Component.translatable("infinite_communications_chat.overlay.new_messages", unseen)
                : Component.translatable("infinite_communications_chat.overlay.bottom");
        buttonWidth = font.width(label) + 10;
        buttonX = Math.max(2, chatWidth - buttonWidth);
        buttonY = TabBar.top(screenHeight) - 14;
        boolean hover = contains(mouseX, mouseY);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        ChatTheme theme = ChatTheme.current();
        Ui.pill(graphics, buttonX, buttonY, buttonWidth, 12, hover ? theme.strong : theme.accent);
        graphics.drawString(font, label, buttonX + 5, buttonY + 2, theme.onAccent, false);
        graphics.pose().popPose();
    }

    /** Bandeau epingle, juste au-dessus de la zone du chat. */
    private static void renderPins(GuiGraphics graphics, Font font, ChatComponent chat, double scale, int chatWidth,
                                   int screenHeight) {
        List<Component> pins = TabState.pinned();
        if (pins.isEmpty()) {
            return;
        }
        int lineHeight = font.lineHeight + 2;
        int chatTop = screenHeight - 40 - TabBar.lift() - (int) Math.ceil(chat.getHeight() * scale);
        int lines = 0;
        for (Component pin : pins) {
            lines += font.split(pin, chatWidth - 10).size();
        }
        int top = Math.max(2, chatTop - lines * lineHeight - 4);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 150);
        ChatTheme theme = ChatTheme.current();
        graphics.fill(0, top, chatWidth, top + lines * lineHeight + 2, (theme.pinBackground & 0xFFFFFF) | 0xD0000000);
        graphics.fill(0, top, 2, top + lines * lineHeight + 2, theme.accent);
        int y = top + 2;
        for (Component pin : pins) {
            for (FormattedCharSequence line : font.split(pin, chatWidth - 10)) {
                graphics.drawString(font, theme.adaptChat(line), 6, y, theme.pinText, false);
                y += lineHeight;
            }
        }
        graphics.pose().popPose();
    }

    /** @return true si le clic a touche le bouton (le chat revient en bas) */
    public static boolean click(double mouseX, double mouseY) {
        if (buttonWidth > 0 && contains(mouseX, mouseY)) {
            Minecraft.getInstance().gui.getChat().resetChatScroll();
            buttonWidth = 0;
            return true;
        }
        return false;
    }

    private static boolean contains(double mouseX, double mouseY) {
        return mouseX >= buttonX && mouseX < buttonX + buttonWidth && mouseY >= buttonY && mouseY < buttonY + 12;
    }
}
