package com.infinitegamingservers.progression;

import java.util.List;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.WrittenBookItem;

final class RankHomeReader {
    static void open(ServerPlayer player, ProgressionServer.Dashboard data, int page, String detail) {
        var pages = new ListTag();
        for (var content : RankHomePages.create(data, page, detail, false)) {
            pages.add(StringTag.valueOf(Component.Serializer.toJson(content)));
        }
        var book = new ItemStack(Items.WRITTEN_BOOK);
        var tag = book.getOrCreateTag();
        tag.put(WrittenBookItem.TAG_PAGES, pages);
        tag.putString(WrittenBookItem.TAG_TITLE, "Playtime Progression");
        tag.putString(WrittenBookItem.TAG_AUTHOR, "Infinite Gaming Servers");
        tag.putInt(WrittenBookItem.TAG_GENERATION, 3);
        tag.putBoolean(WrittenBookItem.TAG_RESOLVED, true);

        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        player.connection.send(new ClientboundBundlePacket(List.of(
                offhand(book), new ClientboundOpenBookPacket(InteractionHand.OFF_HAND), offhand(player.getOffhandItem()))));
    }

    private static ClientboundContainerSetSlotPacket offhand(ItemStack item) {
        return new ClientboundContainerSetSlotPacket(
                ClientboundContainerSetSlotPacket.PLAYER_INVENTORY, 0, Inventory.SLOT_OFFHAND, item);
    }
}
