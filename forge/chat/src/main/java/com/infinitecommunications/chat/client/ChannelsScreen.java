package com.infinitecommunications.chat.client;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.infinitecommunications.chat.net.ClientNetwork;
import com.infinitecommunications.chat.net.TabsProtocol;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Ecran des canaux thematiques (bouton # de la barre d'onglets) : rejoindre ou quitter un canal, et pour le
 * staff, creer un canal public ou prive, y ajouter des joueurs, voir ses membres ou le supprimer.
 *
 * <p>Chaque action passe par les commandes /channel du serveur : les permissions et les verifications restent
 * celles du serveur, l'ecran ne fait que les rendre accessibles.
 */
public final class ChannelsScreen extends ThemedScreen {

    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{2,24}");
    /** Nombre maximal de canaux par page ; moins si l'ecran manque de hauteur. */
    private static final int MAX_ROWS = 7;
    private static final int TOP = 36;
    /** Hauteur de la section de gestion (titre et trois lignes de boutons). */
    private static final int MANAGE_HEIGHT = 84;
    private static final int ROW_HEIGHT = 22;
    private static final int WIDTH = 320;
    /** Delai avant de relire la liste apres une action (le serveur repond en base, de facon asynchrone). */
    private static final int REFRESH_TICKS = 10;

    private List<TabsProtocol.ChannelEntry> channels = List.of();
    private boolean manager;
    private boolean loaded;
    private int page;
    private String selected;
    private boolean newPrivate;
    private String newNameText = "";
    private String playersText = "";
    private int refreshIn = -1;
    /** Canaux par page et position de la section de gestion, calcules selon la taille de l'ecran. */
    private int rows = MAX_ROWS;
    private int manageTop;

    private EditBox newName;
    private EditBox players;

    public ChannelsScreen(Screen parent) {
        super(Component.translatable("infinite_communications_chat.channels.title"), parent);
    }

    /** Ecran ouvert, s'il l'est : pour lui transmettre la liste recue du serveur. */
    public static ChannelsScreen current() {
        return Minecraft.getInstance().screen instanceof ChannelsScreen screen ? screen : null;
    }

    public void onDirectory(TabsProtocol.ChannelDirectory directory) {
        channels = directory.channels();
        manager = directory.manager();
        loaded = true;
        if (selected != null && channels.stream().noneMatch(c -> c.name().equals(selected))) {
            selected = null;
        }
        page = Math.min(page, Math.max(0, (channels.size() - 1) / rows));
        rebuildWidgets();
    }

    /** Les canaux du joueur ont change (ajout, retrait...) : on relit la liste. */
    public void refreshSoon() {
        refreshIn = REFRESH_TICKS;
    }

    @Override
    protected void init() {
        font = UiFont.get();
        if (!loaded) {
            ClientNetwork.requestChannels();
        }
        int left = width / 2 - WIDTH / 2;
        int top = TOP;
        // La section de gestion est ancree en bas, au-dessus de "Termine" ; la liste prend la place restante.
        manageTop = height - 30 - MANAGE_HEIGHT;
        int listBottom = manager ? manageTop - 6 : height - 34;
        rows = Math.max(1, Math.min(MAX_ROWS, (listBottom - top - ROW_HEIGHT) / ROW_HEIGHT));
        page = Math.min(page, Math.max(0, (channels.size() - 1) / rows));

        // ---- liste des canaux, page par page
        for (int i = 0; i < rows; i++) {
            int index = page * rows + i;
            if (index >= channels.size()) {
                break;
            }
            TabsProtocol.ChannelEntry entry = channels.get(index);
            int y = top + i * ROW_HEIGHT;
            Button nameButton = FlatButton.of(rowLabel(entry), b -> {
                selected = entry.name();
                rebuildWidgets();
            }).bounds(left, y, 200, 20).build();
            nameButton.active = manager;
            addRenderableWidget(nameButton);

            Button action;
            if (entry.member()) {
                action = FlatButton.of(Component.translatable("infinite_communications_chat.channels.leave"),
                        b -> run("channel leave " + entry.name())).bounds(left + 204, y, 116, 20).build();
            } else {
                action = FlatButton.of(Component.translatable(entry.isPrivate()
                        ? "infinite_communications_chat.channels.private" : "infinite_communications_chat.channels.join"),
                        b -> run("channel join " + entry.name())).bounds(left + 204, y, 116, 20).build();
                action.active = !entry.isPrivate();
            }
            addRenderableWidget(action);
        }
        int pages = Math.max(1, (channels.size() + rows - 1) / rows);
        int pagerY = top + rows * ROW_HEIGHT;
        if (pages > 1) {
            Button previous = FlatButton.of(Component.literal("<"), b -> {
                page--;
                rebuildWidgets();
            }).bounds(left, pagerY, 20, 20).build();
            previous.active = page > 0;
            Button next = FlatButton.of(Component.literal(">"), b -> {
                page++;
                rebuildWidgets();
            }).bounds(left + WIDTH - 20, pagerY, 20, 20).build();
            next.active = page < pages - 1;
            addRenderableWidget(previous);
            addRenderableWidget(next);
        }

        // ---- gestion (staff)
        if (manager) {
            int y = manageTop + 12;
            newName = FlatEditBox.framed(font, left, y, 150, 20, Component.translatable("infinite_communications_chat.channels.new_name"));
            newName.setHint(Component.translatable("infinite_communications_chat.channels.new_name").withStyle(ChatFormatting.DARK_GRAY));
            newName.setMaxLength(24);
            newName.setValue(newNameText);
            newName.setResponder(value -> newNameText = value);
            addRenderableWidget(newName);
            addRenderableWidget(FlatButton.of(Component.translatable(newPrivate
                    ? "infinite_communications_chat.channels.mode_private" : "infinite_communications_chat.channels.mode_public"), b -> {
                newPrivate = !newPrivate;
                rebuildWidgets();
            }).bounds(left + 154, y, 74, 20).build());
            addRenderableWidget(FlatButton.of(Component.translatable("infinite_communications_chat.channels.create"), b -> {
                String name = newNameText.trim().toLowerCase(Locale.ROOT).replaceFirst("^#", "");
                if (NAME.matcher(name).matches()) {
                    run("channel create " + name + (newPrivate ? " private" : " public"));
                    newNameText = "";
                    selected = name;
                    rebuildWidgets();
                }
            }).bounds(left + 232, y, 88, 20).build());

            y += 24;
            players = FlatEditBox.framed(font, left, y, 150, 20, Component.translatable("infinite_communications_chat.channels.players"));
            players.setHint(Component.translatable("infinite_communications_chat.channels.players").withStyle(ChatFormatting.DARK_GRAY));
            players.setMaxLength(200);
            players.setValue(playersText);
            players.setResponder(value -> playersText = value);
            addRenderableWidget(players);
            Button add = FlatButton.of(Component.translatable("infinite_communications_chat.channels.add", selectedLabel()), b -> {
                if (selected != null && !playersText.isBlank()) {
                    run("channel add " + selected + " " + playersText.trim());
                    playersText = "";
                    rebuildWidgets();
                }
            }).bounds(left + 154, y, 166, 20).build();
            add.active = selected != null;
            addRenderableWidget(add);

            y += 24;
            Button members = FlatButton.of(Component.translatable("infinite_communications_chat.channels.members", selectedLabel()),
                    b -> run("channel members " + selected)).bounds(left, y, 158, 20).build();
            members.active = selected != null;
            addRenderableWidget(members);
            Button delete = FlatButton.of(Component.translatable("infinite_communications_chat.channels.delete", selectedLabel()),
                    b -> confirmDelete()).bounds(left + 162, y, 158, 20).build();
            delete.active = selected != null;
            addRenderableWidget(delete);
        }

        addRenderableWidget(FlatButton.of(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 100, height - 26, 200, 20).primary().build());
    }

    private Component rowLabel(TabsProtocol.ChannelEntry entry) {
        MutableComponent label = Component.literal("#" + entry.name());
        if (entry.isPrivate()) {
            label.append(Component.literal(" ").append(Component.translatable("infinite_communications_chat.channels.private_tag"))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (entry.member()) {
            label.append(Component.literal(" ✔").withStyle(ChatFormatting.GREEN));
        }
        if (entry.name().equals(selected)) {
            label = Component.literal("> ").withStyle(ChatFormatting.GOLD).append(label);
        }
        return label;
    }

    private String selectedLabel() {
        return selected == null ? "..." : "#" + selected;
    }

    private void confirmDelete() {
        String name = selected;
        if (name == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ThemedConfirmScreen(yes -> {
            if (yes) {
                run("channel delete " + name);
                selected = null;
            }
            mc.setScreen(this);
        }, Component.translatable("infinite_communications_chat.channels.delete_title", name),
                Component.translatable("infinite_communications_chat.channels.delete_text")));
    }

    /** Lance une commande /channel, puis relit la liste un peu plus tard. */
    private void run(String command) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            connection.sendCommand(command);
            refreshSoon();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (refreshIn > 0 && --refreshIn == 0) {
            refreshIn = -1;
            ClientNetwork.requestChannels();
        }
    }

    @Override
    protected void drawHeader(GuiGraphics graphics, int mouseX, int mouseY) {
        Component hint = Component.translatable("infinite_communications_chat.channels.feedback");
        graphics.drawString(font, hint, width - font.width(hint) - 8, (HEADER - 8) / 2, theme.muted, false);
    }

    @Override
    protected void drawContent(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!loaded) {
            centered(graphics, Component.translatable("infinite_communications_chat.channels.loading"), TOP + 6, theme.muted);
        } else if (channels.isEmpty()) {
            centered(graphics, Component.translatable("infinite_communications_chat.channels.none"), TOP + 6, theme.muted);
        }
        if (manager) {
            graphics.drawString(font, Component.translatable("infinite_communications_chat.channels.manage"), width / 2 - WIDTH / 2, manageTop, theme.accent, false);
        }
    }
}
