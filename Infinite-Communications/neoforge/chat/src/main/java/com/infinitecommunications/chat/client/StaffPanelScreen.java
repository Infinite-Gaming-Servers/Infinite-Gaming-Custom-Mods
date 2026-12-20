package com.infinitecommunications.chat.client;

import java.util.ArrayList;
import java.util.List;

import com.infinitecommunications.chat.net.ClientNetwork;
import com.infinitecommunications.chat.net.TabsProtocol;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Panel staff (bouton ⚑ de la barre d'onglets) : mode lent et verrou du chat par serveur ou pour tous, annonces
 * automatiques et mots filtres. Le serveur n'envoie que les sections permises, et verifie chaque action.
 */
public final class StaffPanelScreen extends ThemedScreen {

    private enum Section { RULES, ANNOUNCEMENTS, FILTERS, PINS, REPORTS, HISTORY }

    /** Valeurs proposees pour le mode lent, en secondes (0 : desactive). */
    private static final int[] SLOW_STEPS = {0, 3, 5, 10, 15, 30, 60, 120};
    private static final String ALL = "*";
    private static final int WIDTH = 340;
    private static final int TOP = 54;
    private static final int ROW_HEIGHT = 22;
    /** Hauteur du formulaire d'ajout, en bas de l'ecran. */
    private static final int FORM_HEIGHT = 58;

    private TabsProtocol.PanelData data;
    private Section section;
    private int page;
    private int rows = 6;

    // Formulaires (gardes d'une reconstruction a l'autre).
    private String announceText = "";
    private String announceMinutes = "15";
    private int announceServer = -1;
    private boolean announceDiscord;
    private String filterWord = "";
    private boolean filterBlock;
    private String pinText = "";
    private int pinServer = -1;

    public StaffPanelScreen(Screen parent) {
        super(Component.translatable("infinite_communications_chat.panel.title"), parent);
    }

    public static StaffPanelScreen current() {
        return Minecraft.getInstance().screen instanceof StaffPanelScreen screen ? screen : null;
    }

    public void onData(TabsProtocol.PanelData received) {
        data = received;
        if (section == null || !allowed(section)) {
            section = firstAllowed();
            page = 0;
        }
        if (section == Section.HISTORY) {
            activeMutes = canUnmute();
            offset = 0;
            loadPunishments(0);
        }
        rebuildWidgets();
    }

    private boolean allowed(Section s) {
        int bit = switch (s) {
            case RULES -> TabsProtocol.PANEL_RULES;
            case ANNOUNCEMENTS -> TabsProtocol.PANEL_ANNOUNCEMENTS;
            case FILTERS -> TabsProtocol.PANEL_FILTERS;
            case PINS -> TabsProtocol.PANEL_PINS;
            case REPORTS -> TabsProtocol.PANEL_REPORTS;
            case HISTORY -> TabsProtocol.PANEL_HISTORY | TabsProtocol.PANEL_UNMUTE;
        };
        return data != null && (data.access() & bit) != 0;
    }

    private Section firstAllowed() {
        for (Section s : Section.values()) {
            if (allowed(s)) {
                return s;
            }
        }
        return null;
    }

    @Override
    protected void init() {
        font = UiFont.get();
        if (data == null) {
            ClientNetwork.requestPanel();
        }
        int left = Math.max(4, (width - WIDTH) / 2);
        // Onglets des sections (un peu plus larges que le contenu si l'ecran le permet).
        if (data != null && (data.access() & (TabsProtocol.PANEL_DESK | TabsProtocol.PANEL_REPORTS)) != 0) {
            addRenderableWidget(FlatButton.of(Component.literal("Profiles"), b ->
                    minecraft.setScreen(new StaffDesk(this, data.access(), ""))).bounds(width - 78, 4, 72, 18).build());
        }
        List<Section> sections = java.util.Arrays.stream(Section.values()).filter(this::allowed).toList();
        int tabsWidth = Math.min(width - 12, sections.size() * 92);
        int tabWidth = (tabsWidth - (sections.size() - 1) * 4) / Math.max(1, sections.size());
        int tabsLeft = width / 2 - tabsWidth / 2;
        for (int i = 0; i < sections.size(); i++) {
            Section s = sections.get(i);
            Component fullLabel = sectionLabel(s);
            Component title = s == Section.ANNOUNCEMENTS && font.width(fullLabel) > tabWidth - 6 ? Component.literal("Ann.") : fullLabel;
            Button tab = FlatButton.of(title, b -> {
                section = s;
                if (s == Section.HISTORY) {
                    activeMutes = canUnmute();
                    offset = 0;
                    loadPunishments(0);
                }
                page = 0;
                rebuildWidgets();
            }).bounds(tabsLeft + i * (tabWidth + 4), 30, tabWidth, 18).tab(s == section).tooltip(Tooltip.create(fullLabel)).build();

            addRenderableWidget(tab);
        }
        if (section != null) {
            switch (section) {
                case RULES -> initRules(left);
                case ANNOUNCEMENTS -> initAnnouncements(left);
                case FILTERS -> initFilters(left);
                case PINS -> initPins(left);
                case REPORTS -> initReports(left);
                case HISTORY -> initPunishments();
            }
        }
        addRenderableWidget(FlatButton.of(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 65, height - 26, 130, 20).primary().build());
    }

    private Component sectionLabel(Section s) {
        if (s == Section.HISTORY) return Component.literal("History");
        return Component.translatable("infinite_communications_chat.panel." + s.name().toLowerCase());
    }

    // ---------------------------------------------------------------- mode lent et verrou

    private void initRules(int left) {
        int available = Math.min(340, width - 16);
        left = (width - available) / 2;
        int ruleWidth = Math.min(96, available / 3);
        int labelWidth = available - ruleWidth * 2 - 8;
        int ruleHeight = 18;
        List<String[]> scopes = new ArrayList<>();
        scopes.add(new String[] {ALL, Component.translatable("infinite_communications_chat.panel.all_servers").getString()});
        data.servers().stream().sorted(java.util.Comparator.comparing(server -> server.name(), String.CASE_INSENSITIVE_ORDER))
                .forEach(server -> scopes.add(new String[] {server.id(), server.name().isBlank()
                        ? com.infinitecommunications.chat.tabs.TabState.directServerLabel(server.id()) : server.name()}));
        rows = Math.max(1, (height - 34 - TOP - 40) / ruleHeight);
        List<String[]> visible = pageOf(scopes);
        for (int i = 0; i < visible.size(); i++) {
            String scope = visible.get(i)[0];
            TabsProtocol.RuleEntry rule = rule(scope);
            int y = TOP + i * ruleHeight;
            Button name = FlatButton.of(Component.literal(Ui.fit(UiFont.get(), visible.get(i)[1], labelWidth - 8)).withStyle(ALL.equals(scope)
                    ? ChatFormatting.AQUA : ChatFormatting.WHITE), b -> { }).plain().bounds(left, y, labelWidth, 16).build();
            name.active = false;
            addRenderableWidget(name);
            Component slowLabel = rule.slowSeconds() > 0
                    ? Component.translatable("infinite_communications_chat.panel.slow", rule.slowSeconds()).withStyle(ChatFormatting.YELLOW)
                    : Component.translatable("infinite_communications_chat.panel.slow_off");
            Button slow = FlatButton.of(slowLabel, b -> ClientNetwork.panelAction("rule", scope,
                    String.valueOf(nextSlow(rule.slowSeconds())), String.valueOf(rule.locked())))
                    .bounds(left + labelWidth + 4, y, ruleWidth, 16).build();
            slow.setTooltip(Tooltip.create(Component.translatable("infinite_communications_chat.panel.slow_hint")));
            addRenderableWidget(slow);
            addRenderableWidget(FlatButton.of(rule.locked()
                            ? Component.translatable("infinite_communications_chat.panel.locked").withStyle(ChatFormatting.RED)
                            : Component.translatable("infinite_communications_chat.panel.open").withStyle(ChatFormatting.GREEN),
                    b -> ClientNetwork.panelAction("rule", scope, String.valueOf(rule.slowSeconds()),
                            String.valueOf(!rule.locked())))
                    .bounds(left + labelWidth + ruleWidth + 8, y, ruleWidth, 16).build());
        }
        addPager(left, TOP + rows * ruleHeight, scopes.size());
    }

    private TabsProtocol.RuleEntry rule(String scope) {
        return data.rules().stream().filter(r -> r.scope().equals(scope)).findFirst()
                .orElse(new TabsProtocol.RuleEntry(scope, 0, false));
    }

    private static int nextSlow(int current) {
        for (int step : SLOW_STEPS) {
            if (step > current) {
                return step;
            }
        }
        return 0;
    }

    // ---------------------------------------------------------------- annonces

    private List<net.minecraft.util.FormattedCharSequence> previewLines = List.of();

    private static final int PREVIEW_LINE_HEIGHT = 14;

    private int previewRows() {
        return Math.max(1, Math.min(Math.min(3, previewLines.size()), (height - 184) / PREVIEW_LINE_HEIGHT));
    }

    private int previewWidth() {
        return Math.min(540, width - 24) - 12;
    }


    private void drawPreview(GuiGraphics graphics) {
        int bottom = height - 30 - FORM_HEIGHT + 11;
        int top = bottom - previewRows() * PREVIEW_LINE_HEIGHT - 5;
        int x = (width - previewWidth() - 12) / 2;
        int w = previewWidth() + 12;
        Ui.pill(graphics, x, top, w, bottom - top, theme.ground);
        graphics.fill(x, top + 2, x + 2, bottom - 2, theme.accent);
        if (announceText.isBlank()) {
            graphics.drawString(font, Component.translatable("infinite_communications_chat.panel.new_announce"), x + 6, top + 4, theme.muted, false);
            return;
        }
        int start = Math.max(0, previewLines.size() - previewRows());
        for (int i = start; i < previewLines.size(); i++) {
            int y = top + 4 + (i - start) * PREVIEW_LINE_HEIGHT;
            if (i == start && start > 0) graphics.drawString(font, "…", x + 5, y, theme.muted, false);
            graphics.drawString(font, theme.adaptChat(previewLines.get(i)), x + (start > 0 ? 17 : 6), y, theme.text, false);
        }
    }


    private long editing;
    private String savedTargets;

    private void openAnnouncement(TabsProtocol.AnnouncementEntry entry, boolean copy) {
        editing = copy ? 0 : entry.id();
        announceText = entry.message();
        announceMinutes = Integer.toString(entry.intervalMinutes());
        savedTargets = entry.servers();
        announceServer = -1;
        announceDiscord = entry.discord();
        rebuildWidgets();
    }

    private void clearAnnouncement() {
        editing = 0;
        announceText = "";
        announceMinutes = "15";
        savedTargets = null;
        announceServer = -1;
        announceDiscord = false;
    }


    private void initAnnouncements(int origin) {
        int w = previewWidth() + 12;
        int left = (width - w) / 2;
        int formTop = height - 30 - FORM_HEIGHT;
        previewLines = font.split(AnnouncementPreview.parse(announceText.trim()), previewWidth() - 14);
        rows = Math.max(1, (formTop - previewRows() * PREVIEW_LINE_HEIGHT - TOP) / ROW_HEIGHT);
        List<TabsProtocol.AnnouncementEntry> visible = pageOf(data.announcements());
        for (int i = 0; i < visible.size(); i++) {
            TabsProtocol.AnnouncementEntry entry = visible.get(i);
            int y = TOP + i * ROW_HEIGHT;
            MutableComponent label = Component.literal("Edit • " + entry.intervalMinutes() + "m ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(ellipsis(announcementLabel(entry.message()), 30))
                            .withStyle(entry.enabled() ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
            Button text = FlatButton.of(Component.literal(font.plainSubstrByWidth(label.getString(), w - 226))
                    .withStyle(entry.enabled() ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY), b -> openAnnouncement(entry, false)).plain()
                    .bounds(left, y, w - 218, 20).build();
            addRenderableWidget(FlatButton.of(Component.literal("Copy"), b -> openAnnouncement(entry, true))
                    .bounds(left + w - 214, y, 42, 20).build());
            addRenderableWidget(FlatButton.of(Component.literal("Send"), b ->
                    confirm(Component.literal("Send now to " + serversLabel(entry.servers())
                            + (entry.discord() ? " and Discord?" : "?")),
                            () -> ClientNetwork.panelAction("announce_now", Long.toString(entry.id()))))
                    .bounds(left + w - 168, y, 44, 20).build());
            text.setTooltip(Tooltip.create(Component.literal(entry.message()).append("\n")
                    .append(Component.translatable("infinite_communications_chat.panel.announce_info", entry.intervalMinutes(),
                            serversLabel(entry.servers()), Component.translatable(entry.discord()
                                    ? "infinite_communications_chat.panel.yes" : "infinite_communications_chat.panel.no"))
                            .withStyle(ChatFormatting.GRAY))));
            addRenderableWidget(text);
            addRenderableWidget(FlatButton.of(Component.translatable(entry.enabled()
                            ? "infinite_communications_chat.panel.enabled" : "infinite_communications_chat.panel.disabled")
                            .withStyle(entry.enabled() ? ChatFormatting.GREEN : ChatFormatting.GRAY),
                    b -> ClientNetwork.panelAction("announce_toggle", String.valueOf(entry.id()),
                            String.valueOf(!entry.enabled())))
                    .bounds(left + w - 120, y, 60, 20).build());
            addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.panel.delete"),
                    b -> confirm(Component.translatable("infinite_communications_chat.panel.delete_announce"),
                            () -> ClientNetwork.panelAction("announce_delete", String.valueOf(entry.id()))))
                    .bounds(left + w - 56, y, 56, 20).build());
        }
        addPager(left, height - 26, data.announcements().size(), w);
        addRenderableWidget(FlatButton.of(Component.literal("Clear"), b -> {
            clearAnnouncement();
            rebuildWidgets();
        }).bounds(left + w - 82, height - 26, 56, 20).build());

        // ---- formulaire d'ajout
        int y = formTop + 12;

        addRenderableWidget(FlatButton.of(Component.literal("Edit message   ·   " + announceText.length() + " / 4096"), b ->
                minecraft.setScreen(new AnnouncementEditor(this, announceText, value -> announceText = value)))
                .bounds(left, y, w, 20).build());
        y += 24;
        EditBox minutes = FlatEditBox.framed(font, left, y, 40, 20, Component.translatable("infinite_communications_chat.panel.minutes"));
        minutes.setMaxLength(4);
        minutes.setFilter(value -> value.matches("\\d*"));
        minutes.setValue(announceMinutes);
        minutes.setResponder(value -> announceMinutes = value);
        minutes.setTooltip(Tooltip.create(Component.translatable("infinite_communications_chat.panel.minutes")));
        addRenderableWidget(minutes);
        String serverText = savedTargets != null ? serversLabel(savedTargets) : announceServer < 0 || announceServer >= data.servers().size()
                ? Component.translatable("infinite_communications_chat.panel.all_servers").getString()
                : data.servers().get(announceServer).name();
        addRenderableWidget(FlatButton.of(Component.literal(ellipsis(serverText, 18)), b -> {
            savedTargets = null;
            announceServer = announceServer + 1 >= data.servers().size() ? -1 : announceServer + 1;
            rebuildWidgets();
        }).bounds(left + 44, y, w - 216, 20).tooltip(Tooltip.create(Component.translatable("infinite_communications_chat.panel.servers_hint")))
                .build());
        addRenderableWidget(FlatButton.of(Component.translatable(announceDiscord
                        ? "infinite_communications_chat.panel.discord_on" : "infinite_communications_chat.panel.discord_off"), b -> {
            announceDiscord = !announceDiscord;
            rebuildWidgets();
        }).bounds(left + w - 168, y, 84, 20).build());
        addRenderableWidget(FlatButton.of(editing == 0 ? Component.translatable("infinite_communications_chat.panel.add") : Component.literal("Save"), b -> {
            int value = announceMinutes.isEmpty() ? 0 : Integer.parseInt(announceMinutes);
            if (!announceText.isBlank() && value >= 1 && value <= 1440) {
                String servers = savedTargets != null ? savedTargets : announceServer < 0 || announceServer >= data.servers().size()
                        ? ALL : data.servers().get(announceServer).id();
                ClientNetwork.panelAction(editing == 0 ? "announce_add" : "announce_edit", announceText.trim(),
                        String.valueOf(value), servers, String.valueOf(announceDiscord), Long.toString(editing));
                clearAnnouncement();
                rebuildWidgets();
            }
        }).bounds(left + w - 80, y, 80, 20).build());
    }

    private String serversLabel(String servers) {
        if (ALL.equals(servers)) {
            return Component.translatable("infinite_communications_chat.panel.all_servers").getString();
        }
        List<String> names = new ArrayList<>();
        for (String id : servers.split(",")) {
            names.add(data.servers().stream().filter(s -> s.id().equals(id)).map(TabsProtocol.ServerInfo::name)
                    .findFirst().orElse(id));
        }
        return String.join(", ", names);
    }

    // ---------------------------------------------------------------- mots filtres

    private void initFilters(int left) {
        int formTop = height - 30 - FORM_HEIGHT + 24;
        rows = Math.max(1, (formTop - 6 - TOP - ROW_HEIGHT) / ROW_HEIGHT);
        List<TabsProtocol.FilterEntry> visible = pageOf(data.filters());
        for (int i = 0; i < visible.size(); i++) {
            TabsProtocol.FilterEntry entry = visible.get(i);
            int y = TOP + i * ROW_HEIGHT;
            Button word = FlatButton.of(Component.literal(entry.word()), b -> { }).plain().bounds(left, y, 200, 20).build();
            word.active = false;
            addRenderableWidget(word);
            addRenderableWidget(FlatButton.of(actionLabel(entry.block()),
                    b -> ClientNetwork.panelAction("filter_set", entry.word(), String.valueOf(!entry.block())))
                    .bounds(left + 204, y, 76, 20).build());
            addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.panel.delete"),
                    b -> ClientNetwork.panelAction("filter_delete", entry.word()))
                    .bounds(left + 284, y, 56, 20).build());
        }
        addPager(left, TOP + rows * ROW_HEIGHT, data.filters().size());

        int y = formTop + 12;
        EditBox word = FlatEditBox.framed(font, left, y, 200, 20, Component.translatable("infinite_communications_chat.panel.word"));
        word.setHint(Component.translatable("infinite_communications_chat.panel.word").withStyle(ChatFormatting.DARK_GRAY));
        word.setMaxLength(64);
        word.setValue(filterWord);
        word.setResponder(value -> filterWord = value);
        word.setTooltip(Tooltip.create(Component.translatable("infinite_communications_chat.panel.word_hint")));
        addRenderableWidget(word);
        addRenderableWidget(FlatButton.of(actionLabel(filterBlock), b -> {
            filterBlock = !filterBlock;
            rebuildWidgets();
        }).bounds(left + 204, y, 76, 20).build());
        addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.panel.add"), b -> {
            if (!filterWord.isBlank()) {
                ClientNetwork.panelAction("filter_set", filterWord.trim(), String.valueOf(filterBlock));
                filterWord = "";
            }
        }).bounds(left + 284, y, 56, 20).build());
    }

    private static Component actionLabel(boolean block) {
        return block ? Component.translatable("infinite_communications_chat.panel.block").withStyle(ChatFormatting.RED)
                : Component.translatable("infinite_communications_chat.panel.mask").withStyle(ChatFormatting.YELLOW);
    }

    // ---------------------------------------------------------------- messages epingles

    private void initPins(int left) {
        int formTop = height - 30 - FORM_HEIGHT;
        rows = Math.max(1, (formTop - 6 - TOP - ROW_HEIGHT) / ROW_HEIGHT);
        List<TabsProtocol.PinEntry> visible = pageOf(data.pins());
        for (int i = 0; i < visible.size(); i++) {
            TabsProtocol.PinEntry entry = visible.get(i);
            int y = TOP + i * ROW_HEIGHT;
            Button scope = FlatButton.of(Component.literal(ellipsis(scopeName(entry.scope()), 16))
                    .withStyle(ALL.equals(entry.scope()) ? ChatFormatting.AQUA : ChatFormatting.WHITE), b -> { }).plain()
                    .bounds(left, y, 110, 20).build();
            scope.active = false;
            addRenderableWidget(scope);
            Button text = FlatButton.of(Component.literal(ellipsis(stripCodes(entry.message()), 28)), b -> { }).plain()
                    .bounds(left + 114, y, 166, 20).tooltip(Tooltip.create(Component.literal(stripCodes(entry.message()))))
                    .build();
            text.active = false;
            addRenderableWidget(text);
            addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.panel.unpin"),
                    b -> ClientNetwork.panelAction("pin_delete", entry.scope())).bounds(left + 284, y, 56, 20).build());
        }
        addPager(left, TOP + rows * ROW_HEIGHT, data.pins().size());

        int y = formTop + 12;
        EditBox message = FlatEditBox.framed(font, left, y, WIDTH, 20, Component.translatable("infinite_communications_chat.panel.pin_text"));
        message.setHint(Component.translatable("infinite_communications_chat.panel.pin_text").withStyle(ChatFormatting.DARK_GRAY));
        message.setMaxLength(256);
        message.setValue(pinText);
        message.setResponder(value -> pinText = value);
        addRenderableWidget(message);
        y += 24;
        String serverText = pinServer < 0 || pinServer >= data.servers().size()
                ? Component.translatable("infinite_communications_chat.panel.all_servers").getString()
                : data.servers().get(pinServer).name();
        addRenderableWidget(FlatButton.of(Component.literal(ellipsis(serverText, 24)), b -> {
            pinServer = pinServer + 1 >= data.servers().size() ? -1 : pinServer + 1;
            rebuildWidgets();
        }).bounds(left, y, 168, 20).tooltip(Tooltip.create(Component.translatable("infinite_communications_chat.panel.servers_hint"))).build());
        addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.panel.pin"), b -> {
            if (!pinText.isBlank()) {
                String scope = pinServer < 0 || pinServer >= data.servers().size() ? ALL : data.servers().get(pinServer).id();
                ClientNetwork.panelAction("pin_set", scope, pinText.trim());
                pinText = "";
            }
        }).bounds(left + 172, y, 168, 20).build());
    }

    private String scopeName(String scope) {
        return ALL.equals(scope) ? Component.translatable("infinite_communications_chat.panel.all_servers").getString() : serversLabel(scope);
    }

    // ---------------------------------------------------------------- signalements

    private static int nextRequest;
    private int pending;
    private boolean activeMutes;
    private int offset;
    private int pageSize;
    private TabsProtocol.Punishments results;

    private boolean canUnmute() {
        return (data.access() & TabsProtocol.PANEL_UNMUTE) != 0;
    }

    private void loadPunishments(long muteId) {
        pageSize = Math.max(1, Math.min(12, (height - 128) / ROW_HEIGHT));
        pending = ++nextRequest;
        results = null;
        ClientNetwork.panelAction("punishments", Integer.toString(pending), activeMutes ? "mutes" : "history",
                Integer.toString(offset), Integer.toString(pageSize), Long.toString(muteId));
    }

    public void onPunishments(TabsProtocol.Punishments reply) {
        if (section != Section.HISTORY || reply.request() != pending) return;
        results = reply;
        rebuildWidgets();
    }

    private static String date(long timestamp) {
        return java.time.Instant.ofEpochMilli(timestamp).atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    private void initPunishments() {
        int w = Math.min(WIDTH, width - 8);
        int x = (width - w) / 2;
        Button mutes = FlatButton.of(Component.literal("Active mutes"), b -> {
            activeMutes = true;
            offset = 0;
            loadPunishments(0);
            rebuildWidgets();
        }).bounds(x, TOP, 100, 18).tab(activeMutes).build();
        mutes.active = canUnmute();
        addRenderableWidget(mutes);
        Button log = FlatButton.of(Component.literal("All punishments"), b -> {
            activeMutes = false;
            offset = 0;
            loadPunishments(0);
            rebuildWidgets();
        }).bounds(x + 104, TOP, 118, 18).tab(!activeMutes).build();
        log.active = (data.access() & TabsProtocol.PANEL_HISTORY) != 0;
        addRenderableWidget(log);
        addRenderableWidget(FlatButton.of(Component.literal("Refresh"), b -> {
            loadPunishments(0);
            rebuildWidgets();
        }).bounds(x + w - 76, TOP, 76, 18).build());
        if (results == null) return;
        int y = TOP + 22;
        for (var entry : results.entries()) {
            boolean unmute = canUnmute() && entry.kind().equals("MUTE") && entry.state().equals("Active");
            String label = entry.name() + "  ·  " + entry.kind() + "  ·  " + entry.state();
            String details = "#" + entry.id() + "  " + label + "\nBy " + entry.actor() + " on " + entry.server()
                    + "\n" + date(entry.created()) + "\nReason: " + entry.reason();
            if (!entry.kind().equals("WARN")) {
                details += entry.expires() == 0 ? "\nDuration: Permanent" : "\nExpires: " + date(entry.expires());
            }
            if (entry.ended() > 0) details += "\nEnded: " + date(entry.ended()) + " (" + entry.endedBy() + ")";
            int labelWidth = unmute ? w - 76 : w;
            addRenderableWidget(FlatButton.of(Component.literal(font.plainSubstrByWidth(label, labelWidth - 10)), b ->
                    minecraft.setScreen(new StaffDesk(this, data.access(), entry.name())))
                    .plain().bounds(x, y, labelWidth, 20).tooltip(Tooltip.create(Component.literal(details))).build());
            if (unmute) {
                addRenderableWidget(FlatButton.of(Component.literal("Unmute"), b ->
                        confirm(Component.literal("Unmute " + entry.name() + " across all servers?"),
                                () -> loadPunishments(entry.id())))
                        .bounds(x + w - 72, y, 72, 20).build());
            }
            y += ROW_HEIGHT;
        }
        if (offset > 0) addRenderableWidget(FlatButton.of(Component.literal("<"), b -> {
            offset = Math.max(0, offset - pageSize);
            loadPunishments(0);
            rebuildWidgets();
        }).bounds(x, height - 26, 24, 20).build());
        if (results.more()) addRenderableWidget(FlatButton.of(Component.literal(">"), b -> {
            offset += pageSize;
            loadPunishments(0);
            rebuildWidgets();
        }).bounds(x + w - 24, height - 26, 24, 20).build());
    }


    private void initReports(int origin) {
        int w = Math.min(WIDTH, width - 8);
        int left = Math.max(4, origin);
        rows = Math.max(1, (height - 34 - TOP - ROW_HEIGHT) / ROW_HEIGHT);
        List<TabsProtocol.ReportEntry> visible = pageOf(data.reports());
        for (int i = 0; i < visible.size(); i++) {
            TabsProtocol.ReportEntry entry = visible.get(i);
            int y = TOP + i * ROW_HEIGHT;
            String id = String.valueOf(entry.id());
            MutableComponent label = Component.literal(entry.target()).withStyle(ChatFormatting.GOLD);
            if (entry.count() > 1) {
                label.append(Component.literal(" x" + entry.count()).withStyle(ChatFormatting.RED));
            }
            label.append(Component.literal(" " + ellipsis(entry.reason(), 18)).withStyle(ChatFormatting.GRAY));
            Button text = FlatButton.of(label, b -> minecraft.setScreen(new StaffDesk(this, data.access(), "#" + id)))
                    .plain().bounds(left, y, w - 240, 20)
                    .tooltip(Tooltip.create(Component.translatable("infinite_communications_chat.panel.report_info", entry.reporter(),
                            scopeName(entry.serverId()), ago(entry.createdAt()), entry.reason())))
                    .build();
            addRenderableWidget(text);
            addRenderableWidget(FlatButton.of(Component.literal("Evidence"), b ->
                    minecraft.setScreen(new StaffDesk(this, data.access(), "#" + id))).bounds(left + w - 237, y, 59, 20).build());
            addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.panel.report_close"),
                    b -> ClientNetwork.panelAction("report", id, "ignore"))
                    .bounds(left + w - 174, y, 48, 20)
                    .tooltip(Tooltip.create(Component.translatable("infinite_communications_chat.panel.report_close_hint"))).build());
            if ((data.access() & TabsProtocol.PANEL_UNMUTE) != 0)
                addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.panel.report_mute")
                            .withStyle(ChatFormatting.YELLOW),
                    b -> confirm(Component.translatable("infinite_communications_chat.panel.report_mute_confirm", entry.target()),
                            () -> ClientNetwork.panelAction("report", id, "mute")))
                    .bounds(left + w - 122, y, 40, 20).build());
            if ((data.access() & TabsProtocol.PANEL_BAN) != 0)
                addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.panel.report_ban")
                            .withStyle(ChatFormatting.RED),
                    b -> confirm(Component.translatable("infinite_communications_chat.panel.report_ban_confirm", entry.target()),
                            () -> ClientNetwork.panelAction("report", id, "ban")))
                    .bounds(left + w - 78, y, 36, 20).build());
            addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.panel.report_history"),
                    b -> HistoryPopup.open(entry.target(), b.getX() + b.getWidth(), b.getY())).bounds(left + w - 38, y, 38, 20)
                    .tooltip(Tooltip.create(Component.translatable("infinite_communications_chat.panel.report_history_hint"))).build());
        }
        addPager(left, TOP + rows * ROW_HEIGHT, data.reports().size(), w);
    }

    private static Component ago(long time) {
        long minutes = Math.max(0, (System.currentTimeMillis() - time) / 60_000);
        if (minutes < 60) {
            return Component.translatable("infinite_communications_chat.panel.ago_minutes", minutes);
        }
        long hours = minutes / 60;
        return hours < 48 ? Component.translatable("infinite_communications_chat.panel.ago_hours", hours)
                : Component.translatable("infinite_communications_chat.panel.ago_days", hours / 24);
    }

    // ---------------------------------------------------------------- outils

    private <T> List<T> pageOf(List<T> all) {
        int pages = Math.max(1, (all.size() + rows - 1) / rows);
        page = Math.min(page, pages - 1);
        return all.subList(page * rows, Math.min(all.size(), (page + 1) * rows));
    }

    private void addPager(int left, int y, int total) {
        addPager(left, y, total, WIDTH);
    }

    private void addPager(int left, int y, int total, int panelWidth) {
        int pages = Math.max(1, (total + rows - 1) / rows);
        if (pages <= 1) {
            return;
        }
        Button previous = FlatButton.of(Component.literal("<"), b -> {
            page--;
            rebuildWidgets();
        }).bounds(left, y, 20, 20).build();
        previous.active = page > 0;
        Button next = FlatButton.of(Component.literal(">"), b -> {
            page++;
            rebuildWidgets();
        }).bounds(left + panelWidth - 20, y, 20, 20).build();
        next.active = page < pages - 1;
        addRenderableWidget(previous);
        addRenderableWidget(next);
    }

    private void confirm(Component question, Runnable action) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ThemedConfirmScreen(yes -> {
            if (yes) {
                action.run();
            }
            mc.setScreen(this);
        }, question, Component.empty()));
    }

    private static final java.util.regex.Pattern MINI_MESSAGE_TAGS = java.util.regex.Pattern.compile(
            "(?i)</?(?:black|dark_blue|dark_green|dark_aqua|dark_red|dark_purple|gold|gray|grey"
                    + "|dark_gr[ae]y|blue|green|aqua|red|light_purple|yellow|white|#[0-9a-f]{6}"
                    + "|color|colour|c|gradient|rainbow|transition"
                    + "|bold|b|italic|i|em|underlined|u|strikethrough|st|obfuscated|obf|reset)"
                    + "(?::[^<>]*)?/?>");

    private static String announcementLabel(String text) {
        String plain = MINI_MESSAGE_TAGS.matcher(text).replaceAll("");
        return stripCodes(plain.replaceAll("(?i)[&§](?:#[0-9a-f]{6}|x(?:[&§][0-9a-f]){6})", ""));
    }

    private static String stripCodes(String text) {
        return text.replaceAll("[&§][0-9a-fk-orA-FK-OR]", "");
    }

    private static String ellipsis(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    @Override
    protected void drawContent(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = Math.max(4, (width - WIDTH) / 2);
        if (data == null) {
            centered(graphics, Component.translatable("infinite_communications_chat.panel.loading"), TOP + 6, theme.muted);
            return;
        }
        if (section == null) {
            if ((data.access() & TabsProtocol.PANEL_DESK) != 0) centered(graphics, Component.literal("Open Profiles to manage a player."), TOP + 6, theme.muted);
            else centered(graphics, Component.literal("No staff access"), TOP + 6, theme.muted);
            return;
        }
        int toolbarWidth = Math.min(width - 8, 556);
        Ui.surface(graphics, (width - toolbarWidth) / 2, HEADER + 2, toolbarWidth, 22, theme.rail, theme.line);
        Component none = Component.translatable("infinite_communications_chat.panel.none");
        switch (section) {
            case RULES -> {
                var hint = font.split(Component.translatable("infinite_communications_chat.panel.rules_hint"),
                        Math.max(1, width - 16));
                int top = Math.min(height - 33 - hint.size() * 12, TOP + Math.min(rows, 1 + data.servers().size()) * 18 + 22);
                for (var line : hint) {
                    graphics.drawString(font, line, (width - font.width(line)) / 2, top, theme.muted, false);
                    top += 12;
                }
            }
            case ANNOUNCEMENTS -> {
                if (data.announcements().isEmpty()) {
                    centered(graphics, none, TOP + 6, theme.muted);
                }
                drawPreview(graphics);
            }
            case PINS -> {
                if (data.pins().isEmpty()) {
                    centered(graphics, none, TOP + 6, theme.muted);
                }
                graphics.drawString(font, Component.translatable("infinite_communications_chat.panel.new_pin"), left, height - 30 - FORM_HEIGHT, theme.accent, false);
            }
            case HISTORY -> {
                String status = results == null ? "Loading…" : !results.notice().isEmpty() ? results.notice()
                        : results.entries().isEmpty() ? "No entries" : "Hover for details  ·  Page " + (offset / pageSize + 1);
                centered(graphics, Component.literal(status), height - 44, theme.muted);
            }
            case REPORTS -> {
                if (data.reports().isEmpty()) {
                    centered(graphics, Component.translatable("infinite_communications_chat.panel.no_reports"), TOP + 6, theme.muted);
                }
            }
            case FILTERS -> {
                if (data.filters().isEmpty()) {
                    centered(graphics, none, TOP + 6, theme.muted);
                }
                graphics.drawString(font, Component.translatable("infinite_communications_chat.panel.new_word"), left, height - 30 - FORM_HEIGHT + 24, theme.accent, false);
            }
        }
    }
}
