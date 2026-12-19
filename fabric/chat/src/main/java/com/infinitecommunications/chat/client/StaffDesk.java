package com.infinitecommunications.chat.client;

import com.infinitecommunications.chat.net.ClientNetwork;
import com.infinitecommunications.chat.net.TabsProtocol;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public final class StaffDesk extends ThemedScreen {
    private static int sequence;
    private final int rights;
    private String query;
    private String reason = "";
    private String duration = "30m";
    private int request, page, x, w, rows;
    private boolean initial = true;
    private TabsProtocol.StaffDetails result;
    private final List<FormattedCharSequence> body = new ArrayList<>();

    StaffDesk(Screen parent, int rights, String query) {
        super(Component.literal("Staff • Player profiles & evidence"), parent);
        this.rights = rights;
        this.query = query;
    }

    private boolean allowed(int flag) {
        return (rights & flag) != 0;
    }

    private Button button(String text, int left, int y, int width, Runnable task) {
        return addRenderableWidget(FlatButton.of(Component.literal(text), b -> task.run()).bounds(left, y, width, 18).build());
    }

    private EditBox input(String label, int left, int y, int width, int limit, String value) {
        EditBox box = FlatEditBox.framed(font, left, y, width, 18, Component.literal(label));
        box.setMaxLength(limit);
        box.setValue(value);
        return addRenderableWidget(box);
    }

    @Override
    public void onClose() {
        super.onClose();
        ClientNetwork.requestPanel();
    }

    private void lookup() {
        String key = query.trim();
        boolean evidence = key.startsWith("#");
        if (key.isEmpty()) return;
        reason = "";
        duration = "30m";
        request = ++sequence;
        page = 0;
        result = null;
        ClientNetwork.panelAction("desk", Integer.toString(request), evidence ? "evidence" : "lookup",
                evidence ? key.substring(1) : key);
    }

    public void receive(TabsProtocol.StaffDetails details) {
        if (details.request() != request) return;
        result = details;
        page = 0;
        rebuildWidgets();
    }

    private void confirmAction(String action, long id) {
        var target = result;
        boolean lift = id > 0;
        String term = lift || action.equals("Warn") ? "" : duration.trim();
        String why = lift ? "" : reason.trim();
        String detail = lift ? "Revoke punishment #" + id + " across the network"
                : (term.isEmpty() ? "" : term + " • ") + why;
        minecraft.setScreen(new ThemedConfirmScreen(yes -> {
            if (yes) {
                request = ++sequence;
                query = target.player();
                result = null;
                page = 0;
                ClientNetwork.panelAction("desk", Integer.toString(request), action, target.player(), target.uuid(),
                        term, why, Long.toString(id));
            }
            minecraft.setScreen(this);
        }, Component.literal(action + " " + target.player() + "?"), Component.literal(detail)));
    }

    @Override
    protected void init() {
        font = UiFont.get();
        w = Math.min(width - 12, 458);
        x = (width - w) / 2;
        if (initial && !query.isBlank()) lookup();
        initial = false;
        String hint = allowed(TabsProtocol.PANEL_REPORTS) ? "Player name or #report ID" : "Player name";
        EditBox search = input(hint, x, 30, w - 74, 22, query);
        search.setResponder(value -> query = value);
        button("Search", x + w - 70, 30, 70, () -> { lookup(); rebuildWidgets(); });
        boolean profile = result != null && !result.uuid().isEmpty();
        boolean manage = profile && (rights & (TabsProtocol.PANEL_BAN | TabsProtocol.PANEL_UNMUTE | TabsProtocol.PANEL_WARN)) != 0;
        rows = Math.max(1, (height - (manage ? 134 : 90)) / 11);
        body.clear();
        if (result != null) {
            for (String line : result.lines()) body.addAll(font.split(Component.literal(line), w - 14));
        }
        int last = Math.max(0, (body.size() - 1) / rows);
        page = Math.min(page, last);
        button("<", x, height - 22, 24, () -> { page--; rebuildWidgets(); }).active = page > 0;
        button(">", x + w - 24, height - 22, 24, () -> { page++; rebuildWidgets(); }).active = page < last;
        button("Back", width / 2 - 36, height - 22, 72, this::onClose);
        if (!manage) return;
        int y = height - 65;
        EditBox why = input("Reason (required)", x, y, w - 102, 256, reason);
        EditBox term = input("30m, 1d, perm", x + w - 98, y, 98, 16, duration);
        term.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Examples: 15m, 2h, 7d, perm")));
        List<Button> apply = new ArrayList<>();
        int count = (allowed(TabsProtocol.PANEL_WARN) ? 1 : 0)
                + (allowed(TabsProtocol.PANEL_UNMUTE) ? 1 : 0) + (allowed(TabsProtocol.PANEL_BAN) ? 1 : 0);
        int step = Math.min(112, w / Math.max(1, count));
        int pos = x + (w - count * step + 3) / 2;
        if (allowed(TabsProtocol.PANEL_WARN)) {
            apply.add(button("Warn", pos, y + 21, step - 3, () -> confirmAction("Warn", 0)));
            pos += step;
        }
        if (allowed(TabsProtocol.PANEL_UNMUTE)) {
            if (result.mute() == 0) apply.add(button("Mute", pos, y + 21, step - 3, () -> confirmAction("Mute", 0)));
            else button("Unmute", pos, y + 21, step - 3, () -> confirmAction("Unmute", result.mute()));
            pos += step;
        }
        if (allowed(TabsProtocol.PANEL_BAN)) {
            if (result.ban() == 0) apply.add(button("Ban", pos, y + 21, step - 3, () -> confirmAction("Ban", 0)));
            else button("Unban", pos, y + 21, step - 3, () -> confirmAction("Unban", result.ban()));
        }
        apply.forEach(b -> b.active = !reason.isBlank());
        why.setResponder(value -> {
            reason = value;
            apply.forEach(b -> b.active = !reason.isBlank());
        });
        term.setResponder(value -> duration = value);
    }

    @Override
    protected void drawContent(GuiGraphics g, int mx, int my) {
        String heading = result == null ? (request == 0 ? "Search to open a record" : "Loading…")
                : result.player().isEmpty() ? "Staff records" : result.player();
        int pages = Math.max(1, (body.size() + rows - 1) / rows);
        Ui.center(g, font, Component.literal(heading).withStyle(UiFont.bold()), width / 2, 53, theme.strong);
        String counter = (page + 1) + " / " + pages;
        g.drawString(font, counter, x + w - font.width(counter) - 4, 53, theme.muted, false);
        int visible = Math.max(0, Math.min(rows, body.size() - page * rows));
        if (visible > 0) Ui.surface(g, x, 65, w, visible * 11 + 8, theme.rail, theme.line);
        for (int i = 0; i < rows && page * rows + i < body.size(); i++)
            g.drawString(font, body.get(page * rows + i), x + 7, 69 + i * 11, theme.text, false);
    }
}
