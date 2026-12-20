package com.infinitegamingservers.progression;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.infinitegamingservers.progression.DashboardLayout.*;

final class DashboardMenu extends ChestMenu {
    private final SimpleContainer contents;
    private final Map<Integer, Runnable> actions = new HashMap<>();
    private final ProgressionServer service;
    private final ServerPlayer owner;
    private final View view;
    private final int selection;
    private long lastClick;
    private Runnable queuedAction;
    private boolean needsSync;
    private ProgressionServer.Dashboard displayedSlots;
    private Component displayedTitle;

    private DashboardMenu(int id, ServerPlayer player, SimpleContainer contents,
                          ProgressionServer service, View view, int selection, Component title) {
        super(MenuType.GENERIC_9x6, id, player.getInventory(), contents, 6);
        this.contents = contents;
        this.service = service;
        this.owner = player;
        this.view = view;
        this.selection = selection;
        this.displayedTitle = title;
    }

    static void open(ProgressionServer service, ServerPlayer player, View view, int selection) {
        var data = service.dashboard(player);
        if (data == null || !service.graphical(player)) {
            player.sendSystemMessage(Component.literal("The graphical rank dashboard is unavailable."));
            return;
        }
        int index = Math.clamp(selection, 0, view.lastSelection(data.ranks().size()));
        Component title = DashboardGlyphs.title(view, index, data);
        player.openMenu(new SimpleMenuProvider((id, inventory, menuOwner) -> {
            var menu = new DashboardMenu(id, player, new SimpleContainer(54), service, view, index, title);
            menu.populate(data);
            return menu;
        }, title));
    }

    void tick(boolean refreshing) {
        Runnable action = queuedAction;
        queuedAction = null;
        if (action != null) action.run();
        if (owner.containerMenu != this) return;
        if (refreshing && System.nanoTime() - lastClick >= 500_000_000L) refresh();
        if (needsSync && owner.containerMenu == this) {
            needsSync = false;
            broadcastFullState();
        }
    }

    private void refresh() {
        if (!service.graphical(owner)) {
            owner.closeContainer();
            return;
        }
        var data = service.dashboard(owner);
        if (data == null) return;
        if (selection > view.lastSelection(data.ranks().size())) {
            navigate(view, view.lastSelection(data.ranks().size()));
            return;
        }
        var previous = displayedSlots;
        boolean changed = previous.current() != data.current() || !previous.ranks().equals(data.ranks())
                || !previous.limits().equals(data.limits()) || !previous.effective().equals(data.effective())
                || view == View.PROGRESS && (previous.ticks() / 1_200 != data.ticks() / 1_200
                || Math.ceilDiv(previous.progress().remaining(), 1_200) != Math.ceilDiv(data.progress().remaining(), 1_200));
        if (changed) {
            contents.clearContent();
            actions.clear();
            populate(data);
        }
        if (!changed && view != View.OVERVIEW && view != View.PROGRESS) return;
        Component title = DashboardGlyphs.title(view, selection, data);
        if (!title.equals(displayedTitle)) {
            displayedTitle = title;
            // Vanilla only sends a title through the open-screen packet. Reuse the server menu and state.
            owner.connection.send(new ClientboundOpenScreenPacket(containerId, MenuType.GENERIC_9x6, title));
            broadcastFullState();
        } else {
            broadcastChanges();
        }
    }

    private void populate(ProgressionServer.Dashboard data) {
        displayedSlots = data;
        tab(0, "Overview", View.OVERVIEW);
        tab(1, "Ranks", View.JOURNEY);
        tab(2, "Benefits", View.BENEFITS);
        button(slot(0, REFRESH_COLUMN), "Refresh", List.of(), () -> navigate(view, selection), true);
        switch (view) {
            case OVERVIEW -> {
                int next = data.current() + 1;
                clickableRank(data, data.current(), 2, 3, next < data.ranks().size() ? CURRENT : BODY);
                if (next < data.ranks().size()) {
                    clickableRank(data, next, 2, 3, UPCOMING);
                }
                footer("Rank progress", View.PROGRESS);
            }
            case JOURNEY -> {
                int start = selection * RANKS_PER_PAGE;
                for (int index = start; index < Math.min(start + RANKS_PER_PAGE, data.ranks().size()); index++) {
                    clickableRank(data, index, 2 + index - start, 1, BODY);
                }
            }
            case BENEFITS -> footer("Team usage", View.TEAM_USAGE);
            case PROGRESS -> {
                playtimeTooltip(0, "Total playtime", data.ticks(), false);
                if (data.current() + 1 < data.ranks().size()) {
                    playtimeTooltip(1, "Remaining playtime", data.progress().remaining(), true);
                }
            }
            case TEAM_USAGE -> button(40, "Effective team allowances", data.effective().lines(), null, false);
            case DETAILS -> rankTooltip(data, selection);
        }
        arrows(selection > 0, selection < view.lastSelection(data.ranks().size()));
    }

    private void footer(String label, View destination) {
        for (int column = 0; column < SLOT_COLUMNS; column++) {
            button(slot(5, column), label, List.of(), () -> navigate(destination, 0), false);
        }
    }

    private void playtimeTooltip(int index, String label, long ticks, boolean roundUp) {
        var panel = statPanel(index, 96, 25);
        var lines = List.of(DashboardGlyphs.duration(ticks, roundUp), DashboardGlyphs.hours(ticks));
        for (int column = 0; column < SLOT_COLUMNS; column++) {
            if (columnInside(column, panel)) button(slot(5, column), label, lines, null, true);
        }
    }

    private void tab(int index, String label, View destination) {
        for (int column = 2 * index; column < 2 * index + 2; column++) {
            button(slot(1, column), label, List.of(), () -> navigate(destination, 0), false);
        }
    }

    private void arrows(boolean previous, boolean next) {
        if (previous) button(slot(1, PREVIOUS_COLUMN), "Previous", List.of(), () -> navigate(view, selection - 1), true);
        if (next) button(slot(1, NEXT_COLUMN), "Next", List.of(), () -> navigate(view, selection + 1), true);
    }

    private void navigate(View destination, int index) {
        open(service, owner, destination, index);
    }

    private void clickableRank(ProgressionServer.Dashboard data, int index, int row, int height, Rect panel) {
        var rank = data.ranks().get(index);
        var details = rankLore(data, index);
        for (int y = row; y < row + height; y++) {
            for (int column = 0; column < SLOT_COLUMNS; column++) {
                if (columnInside(column, panel)) {
                    button(slot(y, column), rank.name(), details, () -> navigate(View.DETAILS, index), true);
                }
            }
        }
    }

    private void rankTooltip(ProgressionServer.Dashboard data, int index) {
        var rank = data.ranks().get(index);
        var details = rankLore(data, index);
        for (int column = 0; column < SLOT_COLUMNS; column++) {
            if (columnInside(column, CURRENT)) button(slot(3, column), rank.name(), details, null, true);
        }
    }

    private static List<String> rankLore(ProgressionServer.Dashboard data, int index) {
        var limit = data.limits().get(index);
        return List.of(DashboardGlyphs.position(index, data.ranks().size()) + " · " + DashboardGlyphs.status(data, index),
                DashboardGlyphs.milestone(data.ranks().get(index)) + " required",
                "Claim limit: " + ProgressionServer.limit(limit.claims()),
                "Force-load limit: " + ProgressionServer.limit(limit.forceLoads()));
    }

    private void button(int slot, String label, List<String> lines, Runnable action, boolean tooltip) {
        var item = new ItemStack(Items.PAPER);
        item.set(DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(910132));
        item.set(DataComponents.CUSTOM_NAME, Component.literal(label).withStyle(style -> style.withItalic(false)));
        item.set(DataComponents.LORE, new ItemLore(lines.stream().<Component>map(Component::literal).toList()));
        if (!tooltip) item.set(DataComponents.HIDE_TOOLTIP, net.minecraft.util.Unit.INSTANCE);
        contents.setItem(slot, item);
        if (action != null) actions.put(slot, action);
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (player != owner || owner.containerMenu != this) return;
        Runnable action = type == ClickType.PICKUP && button == 0 && getCarried().isEmpty() ? actions.get(slot) : null;
        long now = System.nanoTime();
        needsSync = true;
        if (action == null || now - lastClick < 150_000_000L) return;
        lastClick = now;
        queuedAction = action;
    }

    @Override
    public boolean stillValid(Player player) { return player == owner; }

    @Override
    public boolean canDragTo(Slot slot) { return false; }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) { return false; }

    @Override
    public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
