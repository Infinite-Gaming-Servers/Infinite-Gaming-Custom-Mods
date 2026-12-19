package com.infinitecommunications.chat.client;

import com.infinitecommunications.chat.tabs.ChatTab;
import com.infinitecommunications.chat.tabs.TabState;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Searches open conversations and the built-in chat tabs without changing the draft. */
final class ConversationPicker extends ThemedScreen {
    private static final int ROW = 19;
    private static final int FIRST = 65;
    private final boolean serversOnly;
    private String query = "";
    private List<ChatTab> matches = List.of();
    private int selection, offset, left, span, rows;

    ConversationPicker(Screen parent) {
        this(parent, false);
    }

    ConversationPicker(Screen parent, boolean serversOnly) {
        super(Component.literal(serversOnly ? "Choose a server" : "Find a conversation"), parent);
        this.serversOnly = serversOnly;
    }

    @Override
    protected void init() {
        font = UiFont.get();
        span = Math.min(370, width - 24);
        left = (width - span) / 2;
        rows = Math.max(1, (height - FIRST - 28) / ROW);
        EditBox search = FlatEditBox.framed(font, left, 33, span, 21, Component.literal(serversOnly ? "Search servers" : "Search tabs and usernames"));
        search.setMaxLength(64);
        search.setHint(Component.literal(serversOnly ? "Search servers" : "Search tabs and usernames"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            selection = 0;
            offset = 0;
            filter();
        });
        addRenderableWidget(search);
        setInitialFocus(search);
        filter();
    }

    private String label(ChatTab tab) {
        return tab.label(TabState.serverName()).getString();
    }

    private void filter() {
        String term = query.strip().toLowerCase(Locale.ROOT);
        List<ChatTab> choices = serversOnly ? TabState.directServers().stream()
                .map(server -> ChatTab.channel("@" + server.id())).toList() : TabState.visibleTabs();
        matches = choices.stream().filter(tab ->
                label(tab).toLowerCase(Locale.ROOT).contains(term)
                        || tab.key().toLowerCase(Locale.ROOT).contains(term)).toList();
        selection = Mth.clamp(selection, 0, Math.max(0, matches.size() - 1));
        offset = Mth.clamp(offset, 0, Math.max(0, matches.size() - rows));
    }

    private void open(int index) {
        if (index < 0 || index >= matches.size()) return;
        ChatTab tab = matches.get(index);
        if (serversOnly) TabState.selectDirectServer(tab.key().substring(1));
        else if (TabState.visibleTabs().contains(tab)) TabState.select(tab);
        onClose();
    }

    @Override
    protected void drawContent(GuiGraphics g, int mx, int my) {
        filter();
        int visible = Math.min(rows, matches.size() - offset);
        Ui.surface(g, left, FIRST - 3, span, Math.max(1, visible) * ROW + 6, theme.rail, theme.line);
        if (matches.isEmpty()) {
            centered(g, Component.literal(serversOnly ? "No matching servers" : "No matching conversations"), FIRST + 4, theme.muted);
            return;
        }
        for (int i = 0; i < visible; i++) {
            int index = i + offset;
            ChatTab tab = matches.get(index);
            int y = FIRST + i * ROW;
            boolean hover = mx >= left && mx < left + span && my >= y && my < y + ROW;
            if (hover || index == selection) {
                Ui.round(g, left + 3, y, span - 6, ROW - 1, 4, index == selection ? theme.selected : theme.hover);
            }
            int tone = theme.tabColor(tab.kind());
            Ui.round(g, left + 9, y + 7, 5, 5, 2, tone);
            int unread = TabState.unread(tab);
            String status = tab.equals(TabState.active()) ? "Current" : unread > 99 ? "99+" : unread > 0 ? Integer.toString(unread) : "";
            g.drawString(font, Ui.fit(font, label(tab), span - 28 - font.width(status)), left + 21, y + 5, theme.strong, false);
            g.drawString(font, status, left + span - 7 - font.width(status), y + 5, tone, false);
        }
        if (matches.size() > rows) {
            centered(g, Component.literal((offset + 1) + "–" + (offset + visible) + " of " + matches.size()),
                    FIRST + visible * ROW + 8, theme.muted);
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            open(selection);
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            selection = Mth.clamp(selection + (key == GLFW.GLFW_KEY_UP ? -1 : 1), 0, Math.max(0, matches.size() - 1));
            if (selection < offset) offset = selection;
            if (selection >= offset + rows) offset = selection - rows + 1;
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && x >= left && x < left + span && y >= FIRST && y < FIRST + rows * ROW) {
            open(offset + (int) ((y - FIRST) / ROW));
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        offset = Mth.clamp(offset - (int) Math.signum(vertical) * 3, 0, Math.max(0, matches.size() - rows));
        selection = Mth.clamp(selection, offset, Math.max(offset, Math.min(matches.size() - 1, offset + rows - 1)));
        return true;
    }
}
