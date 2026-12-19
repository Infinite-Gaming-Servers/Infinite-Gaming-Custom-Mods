package com.infinitecommunications.chat.client;

import java.util.ArrayList;
import java.util.List;

import com.infinitecommunications.chat.InfiniteCommunicationsChat;
import com.infinitecommunications.chat.mixin.EditBoxAccessor;
import com.infinitecommunications.chat.net.ClientNetwork;
import com.infinitecommunications.chat.tabs.ChatTab;
import com.infinitecommunications.chat.tabs.TabState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;

/**
 * Barre d'onglets, dessinee juste au-dessus de la zone de saisie quand le chat est ouvert. Elle occupe
 * l'espace libre entre la saisie et les messages. Apres les onglets : le bouton des reglages et la
 * destination de ce qu'on ecrit.
 */
public final class TabBar {

    public static final int HEIGHT = 14;
    /** Distance entre le bas de l'ecran et le haut de la barre. */
    public static final int OFFSET_FROM_BOTTOM = 30;
    private static final int PADDING = 5;
    private static final int GAP = 2;


    private record Slot(ChatTab tab, int x, int width) {
    }

    /** Bouton des reglages, au bout de la barre. */
    private static final int GEAR_WIDTH = 14;
    private static int gearX = -1;
    /** Bouton "#" (ecran Canaux), juste apres la roue dentee ; -1 si le serveur ne le gere pas. */
    private static int channelsX = -1;
    /** Bouton du panel staff, a la suite ; -1 s'il n'est pas propose. */
    private static int panelX = -1;
    /** Bouton du selecteur d'emojis. */
    private static int emojiX = -1;
    private static int overflowX = -1;
    private static int serversX = -1;

    private static final List<Slot> slots = new ArrayList<>();
    private static int top;

    private TabBar() {
    }

    // Reserve the left half of the hotbar, offhand slot and a small gap, in GUI units.
    private static final int HOTBAR_MARGIN = 91 + 29 + 6;
    private static final int MIN_DOCK_WIDTH = 320;
    private static final int HUD_HEIGHT = 54;
    private static final boolean CHAT_PLUS = net.minecraftforge.fml.ModList.get().isLoaded("chatplus");

    private static int dockWidth(int screenWidth) {
        int available = screenWidth / 2 - HOTBAR_MARGIN;
        return available >= MIN_DOCK_WIDTH ? available : screenWidth;
    }

    public static int lift() {
        Minecraft game = Minecraft.getInstance();
        if (CHAT_PLUS || !TabState.isEnabled() || !(game.screen instanceof ChatScreen)) return 0;
        int width = game.getWindow().getGuiScaledWidth();
        return dockWidth(width) == width ? HUD_HEIGHT : 0;
    }

    public static int suggestionOffset() {
        return !CHAT_PLUS && TabState.isEnabled() ? lift() + OFFSET_FROM_BOTTOM - 10 : 0;
    }

    public static int top(int screenHeight) {
        return screenHeight - lift() - OFFSET_FROM_BOTTOM;
    }

    private static int alpha(int color, int alpha) {
        return (color & 0xFFFFFF) | alpha << 24;
    }

    private static Component destination(boolean command) {
        return command ? Component.literal("Command") : TabState.targetLabel();
    }

    private static boolean directServer() {
        return TabState.active().kind() == ChatTab.Kind.CHANNEL && TabState.active().key().startsWith("@");
    }

    // Minecraft draws the input before the overlay. Measure the current tabs here
    // so opening chat, resizing, and switching destinations never use stale bounds.
    public static int composerWidth(EditBox input, int left, int right) {
        if (!TabState.isEnabled()) return right - left;
        Minecraft game = Minecraft.getInstance();
        Font font = UiFont.get();
        right = Math.min(right, dockWidth(game.getWindow().getGuiScaledWidth()) - 2);
        int buttons = 2; // Settings and emoji
        if (!TabState.directServers().isEmpty()) buttons++;
        if (ClientNetwork.supportsChannelsScreen()) buttons++;
        if (TabState.hasPanel() && ClientNetwork.supportsPanel()) buttons++;

        String value = input.getValue();
        int targetWidth = font.width(destination(value.startsWith("/")));
        int end = 3 + buttons * (GEAR_WIDTH + GAP)
                + (directServer() ? targetWidth + 10 : PADDING + targetWidth + 3);
        for (ChatTab tab : TabState.visibleTabs()) {
            end += tabWidth(font, tab) + GAP;
            if (end >= right) break;
        }

        EditBoxAccessor state = (EditBoxAccessor) input;
        String suggestion = state.infinite_communications_chat$suggestion();
        int text = game.font.width(value);
        int extent = text + (suggestion == null ? 0 : game.font.width(suggestion));
        int idle = Math.max(game.gui.getChat().getWidth() + 4, end - left);
        int width = Math.min(right - left, Math.max(idle, extent + 16));
        int inner = Math.max(1, width - 4);
        if (input.getWidth() != inner) input.setWidth(inner);
        // A paste can scroll the old, narrower field before this render.
        if (text < inner && state.infinite_communications_chat$displayPos() != 0) {
            state.infinite_communications_chat$setDisplayPos(0);
        }
        return width;
    }

    /** @return l'abscisse ou s'arrete la barre d'onglets */
    public static int render(GuiGraphics graphics, int screenWidth, int screenHeight, int mouseX, int mouseY) {
        Font font = UiFont.get();
        ChatTheme theme = ChatTheme.current();
        int idle = alpha(theme.rail, 0xE8);
        int hovered = alpha(theme.hover, 0xE0);
        screenWidth = dockWidth(screenWidth);
        top = top(screenHeight);
        slots.clear();
        // Place gardee pour les boutons, dessines juste apres le dernier onglet : le coin droit de l'ecran
        // est souvent pris par les boutons d'autres mods (No Chat Reports...).
        boolean serverPicker = !TabState.directServers().isEmpty();
        boolean command = Minecraft.getInstance().screen instanceof com.infinitecommunications.chat.mixin.ChatScreenAccessor chat
                && chat.infinite_communications_chat$input() != null
                && chat.infinite_communications_chat$input().getValue().startsWith("/");
        Component target = destination(command);
        boolean direct = directServer();
        int scopeWidth = direct ? Math.min(font.width(target) + 10, Math.max(32, screenWidth / 3)) : 0;
        int limit = screenWidth - 4 - scopeWidth - (direct ? GAP : 0)
                - (GEAR_WIDTH + GAP) * (serverPicker ? 5 : 4);
        int x = 3;
        var tabs = TabState.visibleTabs();
        int fit = 0;
        int total = x;
        while (fit < tabs.size() && total + tabWidth(font, tabs.get(fit)) <= limit) {
            total += tabWidth(font, tabs.get(fit++)) + GAP;
        }
        boolean overflow = fit < tabs.size();
        if (overflow) limit -= GEAR_WIDTH + GAP;
        int start = 0;
        int activeIndex = tabs.indexOf(TabState.active());
        if (overflow && activeIndex >= 0) {
            int throughActive = x;
            for (int i = 0; i <= activeIndex; i++) throughActive += tabWidth(font, tabs.get(i)) + GAP;
            while (start < activeIndex && throughActive - GAP > limit) throughActive -= tabWidth(font, tabs.get(start++)) + GAP;
        }
        for (int i = start; i < tabs.size() && x + 20 <= limit; i++) {
            ChatTab tab = tabs.get(i);
            int width = Math.min(tabWidth(font, tab), limit - x);
            boolean active = tab.equals(TabState.active());
            if (!active && width < tabWidth(font, tab)) break;
            boolean mention = !active && TabState.isMentioned(tab);
            boolean hover = contains(x, width, mouseX, mouseY);
            int tone = mention ? theme.danger : theme.tabColor(tab.kind());
            Ui.surface(graphics, x, top, width, HEIGHT, active ? theme.selected : hover ? hovered : idle,
                    active || mention ? tone : theme.line);
            Ui.round(graphics, x + 4, top + 5, 4, 4, 2, tone);

            String badge = unread(tab);
            int badgeWidth = badge.isEmpty() ? 0 : font.width(badge) + 7;
            String name = Ui.fit(font, tab.label(TabState.serverName()).getString(), Math.max(1, width - 13 - badgeWidth));
            graphics.drawString(font, name, x + 11, top + 3, active || hover ? theme.strong : theme.text, false);
            if (badgeWidth > 0 && width >= badgeWidth + 22) {
                int badgeX = x + width - badgeWidth - 2;
                Ui.round(graphics, badgeX, top + 2, badgeWidth, 10, 4, theme.field);
                graphics.drawString(font, badge, badgeX + 3, top + 3, tone, false);
            }
            slots.add(new Slot(tab, x, width));
            x += width + GAP;
        }
        overflowX = overflow ? x : -1;
        if (overflow) {
            boolean hover = contains(x, GEAR_WIDTH, mouseX, mouseY);
            Ui.surface(graphics, x, top, GEAR_WIDTH, HEIGHT, hover ? theme.hover : idle, theme.line);
            graphics.drawString(font, "…", x + (GEAR_WIDTH - font.width("…")) / 2, top + 3, theme.strong, false);
            x += GEAR_WIDTH + GAP;
        }
        serversX = serverPicker ? x : -1;
        if (serverPicker) x = iconButton(graphics, x, Ui.GLOBE, theme, mouseX, mouseY);
        gearX = x;
        x = iconButton(graphics, x, Ui.GEAR, theme, mouseX, mouseY);
        channelsX = -1;
        if (ClientNetwork.supportsChannelsScreen()) {
            channelsX = x;
            x = iconButton(graphics, x, Ui.HASH, theme, mouseX, mouseY);
        }
        panelX = -1;
        if (TabState.hasPanel() && ClientNetwork.supportsPanel()) {
            panelX = x;
            x = iconButton(graphics, x, Ui.SHIELD, theme, mouseX, mouseY);
        }
        emojiX = x;
        boolean emojiHover = contains(emojiX, GEAR_WIDTH, mouseX, mouseY);
        Ui.pill(graphics, emojiX, top, GEAR_WIDTH, HEIGHT, emojiHover || EmojiPicker.isOpen() ? hovered : idle);
        graphics.drawString(font, Emojis.glyph("smile"), emojiX + 3, top + 2, 0xFFFFFFFF, false);
        x += GEAR_WIDTH + GAP;
        int end = x;
        limit = screenWidth - 2;

        // Ou part ce que le joueur ecrit.
        int infoX = x + PADDING;
        if (direct) {
            int scopeX = Math.min(x, screenWidth - 3 - scopeWidth);
            int tone = command ? theme.secondary : theme.tabColor(TabState.active().kind());
            Ui.surface(graphics, scopeX, top, scopeWidth, HEIGHT, theme.field, tone);
            String label = Ui.fit(font, target.getString(), scopeWidth - 10);
            graphics.drawString(font, label, scopeX + 5, top + 3, theme.strong, false);
        } else if (infoX + font.width(target) < limit) {
            Ui.surface(graphics, infoX - 3, top, font.width(target) + 6, HEIGHT, idle, theme.line);
            graphics.drawString(font, target, infoX, top + 3, theme.tabColor(TabState.active().kind()), false);
        }
        return end;
    }

    private static int iconButton(GuiGraphics graphics, int x, Ui.Icon icon, ChatTheme theme, int mouseX, int mouseY) {
        boolean hover = contains(x, GEAR_WIDTH, mouseX, mouseY);
        Ui.surface(graphics, x, top, GEAR_WIDTH, HEIGHT, hover ? theme.hover : theme.rail, theme.line);
        Ui.icon(graphics, icon, x + (GEAR_WIDTH - Ui.ICON) / 2, top + (HEIGHT - Ui.ICON) / 2, hover ? theme.strong : theme.muted);
        return x + GEAR_WIDTH + GAP;
    }

    /**
     * Clic gauche : ouvre l'onglet ; clic droit sur une conversation privee : la ferme.
     *
     * @return true si le clic a touche un onglet
     */
    public static boolean click(double mouseX, double mouseY, int button) {
        if (serversX >= 0 && button == 0 && contains(serversX, GEAR_WIDTH, mouseX, mouseY)) {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new ConversationPicker(mc.screen, true));
            return true;
        }
        if (overflowX >= 0 && button == 0 && contains(overflowX, GEAR_WIDTH, mouseX, mouseY)) {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new ConversationPicker(mc.screen));
            return true;
        }
        if (gearX >= 0 && button == 0 && contains(gearX, GEAR_WIDTH, mouseX, mouseY)) {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new ChatSettingsScreen(mc.screen));
            return true;
        }
        if (channelsX >= 0 && button == 0 && contains(channelsX, GEAR_WIDTH, mouseX, mouseY)) {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new ChannelsScreen(mc.screen));
            return true;
        }
        if (emojiX >= 0 && button == 0 && contains(emojiX, GEAR_WIDTH, mouseX, mouseY)) {
            EmojiPicker.toggle();
            return true;
        }
        if (panelX >= 0 && button == 0 && contains(panelX, GEAR_WIDTH, mouseX, mouseY)) {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new StaffPanelScreen(mc.screen));
            return true;
        }
        for (Slot slot : slots) {
            if (contains(slot.x(), slot.width(), mouseX, mouseY)) {
                if (button == 1) {
                    TabState.close(slot.tab());
                } else {
                    TabState.select(slot.tab());
                }
                return true;
            }
        }
        return false;
    }

    public static boolean isEmojiButton(double mouseX, double mouseY) {
        return emojiX >= 0 && contains(emojiX, GEAR_WIDTH, mouseX, mouseY);
    }

    private static boolean contains(int x, int width, double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= top && mouseY < top + HEIGHT;
    }

    private static String unread(ChatTab tab) {
        int count = TabState.unread(tab);
        return count == 0 ? "" : count > 99 ? "99+" : Integer.toString(count);
    }

    private static int tabWidth(Font font, ChatTab tab) {
        String badge = unread(tab);
        int badgeWidth = badge.isEmpty() ? 0 : font.width(badge) + 7;
        return Math.max(24, font.width(tab.label(TabState.serverName())) + 15 + badgeWidth);
    }
}