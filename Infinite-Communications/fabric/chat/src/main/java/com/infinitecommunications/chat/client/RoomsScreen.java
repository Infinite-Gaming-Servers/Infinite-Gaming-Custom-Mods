package com.infinitecommunications.chat.client;

import com.infinitecommunications.chat.tabs.ChatTab;
import com.infinitecommunications.chat.tabs.TabState;
import com.infinitecommunications.chat.net.ClientNetwork;
import com.infinitecommunications.chat.net.TabsProtocol;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

public final class RoomsScreen extends Screen {
    private static final int ROW = 18;
    private final String initial;
    private final List<FormattedCharSequence> lines = new ArrayList<>();
    private EditBox input;
    private ChatTab room;
    private int sidebar;
    private int first;
    private int scroll;
    private long revision = -1;

    public RoomsScreen(String initial) {
        super(Component.literal("Rooms"));
        this.initial = initial;
    }

    @Override
    protected void init() {
        String text = input == null ? initial : input.getValue();
        sidebar = Math.min(152, width / 3);
        room = TabState.active();
        input = new EditBox(font, sidebar + 10, height - 21, width - sidebar - 62, 15, Component.literal("Message"));
        input.setMaxLength(limit());
        input.setBordered(false);
        input.setCanLoseFocus(false);
        input.setTextColor(ChatTheme.current().strong);
        input.setValue(text.isEmpty() ? Drafts.read(room) : text);
        addRenderableWidget(input);
        setInitialFocus(input);
        revision = -1;
        reveal();
    }

    private int limit() {
        return room.kind() == ChatTab.Kind.CONVERSATION ? Math.max(0, 251 - room.key().length()) : 256;
    }

    private int rows() {
        return Math.max(1, (height - 53) / ROW);
    }

    private void reveal() {
        int index = TabState.visibleTabs().indexOf(room);
        first = Math.max(0, Math.min(first, index));
        first = Math.max(first, index - rows() + 1);
    }

    private void change(ChatTab next) {
        if (room.equals(next)) return;
        Drafts.save(room, input.getValue());
        TabState.select(next);
        room = TabState.active();
        input.setMaxLength(limit());
        input.setValue(Drafts.read(room));
        revision = -1;
        scroll = 0;
        reveal();
    }

    @Override
    public void tick() {
        if (!TabState.isEnabled()) {
            onClose();
        } else if (!room.equals(TabState.active())) {
            change(TabState.active());
        }
    }

    @Override
    public void removed() {
        if (input != null && TabState.isEnabled()) Drafts.save(room, input.getValue());
    }

    public String typingText() {
        if (input == null || input.getValue().startsWith("/") || !room.equals(TabState.active())) return "";
        return switch (TabState.target()) {
            case GLOBAL, LOCAL -> input.getValue();
            default -> "";
        };
    }

    private void send() {
        String text = input.getValue().strip();
        var connection = minecraft.getConnection();
        if (text.isEmpty() || connection == null || !TabState.isEnabled() || !room.equals(TabState.active())) return;
        if (text.startsWith("/")) {
            if (text.length() == 1) return;
            connection.sendCommand(text.substring(1));
        } else {
            switch (TabState.target()) {
                case STAFF -> ClientNetwork.sendTo(TabsProtocol.CHANNEL_STAFF, text);
                case TEAM -> ClientNetwork.sendTo(TabsProtocol.CHANNEL_TEAM, text);
                case CHANNEL -> ClientNetwork.sendTo(TabsProtocol.CHANNEL_PREFIX + room.key(), text);
                case CONVERSATION -> {
                    String command = "msg " + room.key() + " " + text;
                    if (command.length() > 256) return;
                    connection.sendCommand(command);
                }
                case LOCAL, GLOBAL -> connection.sendChat(text);
                default -> { return; }
            }
        }
        input.setValue("");
        Drafts.save(room, "");
        scroll = 0;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            send();
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) {
            List<ChatTab> tabs = TabState.visibleTabs();
            if (!tabs.isEmpty()) change(tabs.get(Math.floorMod(tabs.indexOf(room) + ((modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1), tabs.size())));
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return super.mouseClicked(x, y, button);
        if (x < sidebar) {
            if (y < 24 && x >= sidebar - 46 && x < sidebar - 25 && TabState.hasPanel() && ClientNetwork.supportsPanel()) {
                minecraft.setScreen(new StaffPanelScreen(this));
                return true;
            }
            if (y < 24 && x >= sidebar - 25) {
                minecraft.setScreen(new ChatSettingsScreen(this));
                return true;
            }
            if (y >= height - 23) {
                if (x >= sidebar / 2 && !TabState.directServers().isEmpty()) {
                    minecraft.setScreen(new ConversationPicker(this, true));
                } else {
                    ViewSwitch.toClassic(input.getValue());
                }
            } else if (y >= 26 && y < 26 + rows() * ROW) {
                List<ChatTab> tabs = TabState.visibleTabs();
                int index = first + ((int)y - 26) / ROW;
                if (index < tabs.size()) change(tabs.get(index));
            }
            return true;
        }
        if (x >= width - 48 && y >= height - 28) {
            send();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double delta) {
        int step = (int)Math.signum(delta);
        if (x < sidebar) first = Math.max(0, Math.min(first - step, TabState.visibleTabs().size() - rows()));
        else scroll = Math.max(0, Math.min(scroll + step * 3, lines.size() - pageSize()));
        return true;
    }

    private int pageSize() {
        return Math.max(1, (height - 64) / 12);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float tick) {
        ChatTheme t = ChatTheme.current();
        g.fill(0, 0, width, height, t.ground);
        g.fill(0, 0, sidebar, height, t.rail);
        g.fill(sidebar, 0, sidebar + 1, height, t.line);
        g.drawString(font, Component.literal("Rooms").withStyle(UiFont.bold()), 9, 9, t.strong, false);
        Ui.icon(g, Ui.GEAR, sidebar - 17, 8, t.accent);
        if (TabState.hasPanel() && ClientNetwork.supportsPanel()) Ui.icon(g, Ui.SHIELD, sidebar - 40, 8, t.accent);
        List<ChatTab> tabs = TabState.visibleTabs();
        first = Math.max(0, Math.min(first, tabs.size() - rows()));
        for (int i = first; i < Math.min(tabs.size(), first + rows()); i++) {
            ChatTab tab = tabs.get(i);
            int y = 26 + ROW * (i - first);
            boolean selected = tab.equals(room);
            if (selected || (mx < sidebar && my >= y && my < y + ROW))
                Ui.pill(g, 4, y, sidebar - 8, ROW - 1, selected ? t.selected : t.hover);
            if (selected) g.fill(4, y + 3, 6, y + ROW - 4, t.tabColor(tab.kind()));
            int count = TabState.unread(tab);
            String badge = count > 99 ? "99+" : Integer.toString(count);
            String label = tab.label(TabState.serverName()).getString();
            g.drawString(font, font.plainSubstrByWidth(label, sidebar - (count > 0 ? 42 : 18)), 10, y + 5,
                    selected ? t.strong : t.text, false);
            if (count > 0) g.drawString(font, badge, sidebar - 9 - font.width(badge), y + 5,
                    TabState.isMentioned(tab) ? t.mention : t.accent, false);
        }
        ViewSwitch.render(g, 7, height - 19, mx, my, true, t);
        g.drawString(font, "Classic", 23, height - 17, t.muted, false);
        if (!TabState.directServers().isEmpty()) {
            g.drawString(font, "Servers", sidebar - 8 - font.width("Servers"), height - 17, t.accent, false);
        }
        int left = sidebar + 10;
        Ui.center(g, font, room.label(TabState.serverName()).copy().withStyle(UiFont.bold()), (width + sidebar) / 2, 9, t.strong);
        g.fill(sidebar + 1, 23, width, 24, t.line);
        if (revision != TabState.revision()) {
            lines.clear();
            for (var entry : TabState.sessionLines(room)) lines.addAll(font.split(entry.content(), width - left - 10));
            revision = TabState.revision();
        }
        scroll = Math.max(0, Math.min(scroll, lines.size() - pageSize()));
        int end = lines.size() - scroll;
        for (int i = end - 1; i >= Math.max(0, end - pageSize()); i--) {
            g.drawString(font, t.adaptChat(lines.get(i)), left, height - 51 - (end - 1 - i) * 12, t.text, false);
        }
        if (lines.isEmpty()) Ui.center(g, font, Component.literal("No messages this session"), (width + sidebar) / 2, (height - 42) / 2, t.muted);
        String scope = input != null && input.getValue().startsWith("/") ? "Command" : TabState.targetLabel().getString();
        g.drawString(font, Ui.fit(font, scope, Math.max(1, width - left - 8)), left, height - 38, t.strong, false);
        Ui.surface(g, sidebar + 5, height - 27, width - sidebar - 57, 22, t.field, t.tabColor(room.kind()));
        Ui.pill(g, width - 48, height - 27, 43, 22, t.accent);
        Ui.center(g, font, Component.literal("Send"), width - 27, height - 20, t.onAccent);
        input.render(g, mx, my, tick);
    }
}
