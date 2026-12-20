package com.infinitegamingservers.progression;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

final class RankHomeReader {
    static void open(ServerPlayer player, ProgressionServer.Dashboard data, int page, String detail) {
        var pages = RankHomePages.create(data, page, detail, true).stream().map(Filterable::passThrough).toList();
        var book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("Playtime Progression"), "Infinite Gaming Servers", 3, pages, true));

        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        var original = player.getOffhandItem();
        // The client takes a snapshot of the book when it opens the reader. A bundle
        // supplies the book and restores the real offhand in the same client task.
        player.connection.send(new ClientboundBundlePacket(List.of(
                offhand(book), new ClientboundOpenBookPacket(InteractionHand.OFF_HAND), offhand(original))));
    }

    private static ClientboundContainerSetSlotPacket offhand(ItemStack item) {
        return new ClientboundContainerSetSlotPacket(
                ClientboundContainerSetSlotPacket.PLAYER_INVENTORY, 0, Inventory.SLOT_OFFHAND, item);
    }
}
