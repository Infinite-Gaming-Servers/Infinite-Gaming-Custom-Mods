package com.infinitegamingservers.progression;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundResourcePackPacket;
import net.minecraft.network.protocol.game.ServerboundResourcePackPacket.Action;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

public final class PackDelivery {
    private static final Map<ServerGamePacketListenerImpl, Action> STATUS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ServerGamePacketListenerImpl, PackSettings> REQUESTS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private PackDelivery() {}

    public static void record(ServerGamePacketListenerImpl connection, Action action) {
        STATUS.put(connection, action);
        var request = REQUESTS.get(connection);
        if (request != null && request.required() && (action == Action.DECLINED || action == Action.FAILED_DOWNLOAD)) {
            connection.disconnect(Component.literal("IGS Resources must load to join this server."));
        }
    }

    static void push(ServerPlayer player, PackSettings settings) {
        if (settings.url().isEmpty() || player.server.getServerResourcePack().isPresent()) return;
        STATUS.remove(player.connection);
        REQUESTS.put(player.connection, settings);
        player.connection.send(new ClientboundResourcePackPacket(settings.url(), settings.sha1(),
                settings.required(), Component.literal(settings.prompt())));
    }

    static boolean loaded(ServerPlayer player, PackSettings settings) {
        return matchesRequest(player, settings) && STATUS.get(player.connection) == Action.SUCCESSFULLY_LOADED;
    }

    static String status(ServerPlayer player, PackSettings settings) {
        boolean vanilla = player.server.getServerResourcePack().isPresent();
        if (!matchesRequest(player, settings)) {
            return vanilla ? "Server resource pack does not match the configured IGS SHA-1."
                    : "No matching server download is configured for IGS Resources.";
        }
        var action = STATUS.get(player.connection);
        return (vanilla ? "Vanilla download" : "Mod-managed download")
                + " · " + (action == null ? "awaiting player response" : action.name());
    }

    private static boolean matchesRequest(ServerPlayer player, PackSettings settings) {
        var vanilla = player.server.getServerResourcePack();
        if (vanilla.isPresent()) return settings.matchesVanilla(null, vanilla.get().hash());
        var request = REQUESTS.get(player.connection);
        return request != null && request.sha1().equalsIgnoreCase(settings.sha1());
    }
}
