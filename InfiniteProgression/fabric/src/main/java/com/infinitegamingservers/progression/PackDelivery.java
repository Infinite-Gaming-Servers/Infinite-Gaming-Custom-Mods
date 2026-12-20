package com.infinitegamingservers.progression;

import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

public final class PackDelivery {
    private static final Map<Connection, Map<UUID, ServerboundResourcePackPacket.Action>> STATUS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<Connection, UUID> REQUIRED =
            Collections.synchronizedMap(new WeakHashMap<>());

    private PackDelivery() {}

    public static boolean record(Connection connection, ServerboundResourcePackPacket response) {
        synchronized (STATUS) {
            var status = STATUS.computeIfAbsent(connection, ignored -> new java.util.HashMap<>());
            if (status.size() < 16 || status.containsKey(response.id())) status.put(response.id(), response.action());
        }
        return response.id().equals(REQUIRED.get(connection)) && response.action().isTerminal()
                && response.action() != ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED;
    }

    static void push(ServerPlayer player, PackSettings settings) {
        if (settings.url().isEmpty() || player.getServer().getServerResourcePack().isPresent()) return;
        if (settings.required()) REQUIRED.put(((com.infinitegamingservers.progression.mixin.ConnectionAccess) player.connection).progression$getConnection(), settings.id());
        player.connection.send(new ClientboundResourcePackPushPacket(settings.id(), settings.url(), settings.sha1(),
                settings.required(), Optional.of(Component.literal(settings.prompt()))));
    }

    static boolean loaded(ServerPlayer player, PackSettings settings) {
        return received(player, expectedPack(player, settings)) == ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED;
    }

    static String status(ServerPlayer player, PackSettings settings) {
        UUID expected = expectedPack(player, settings);
        boolean vanilla = player.getServer().getServerResourcePack().isPresent();
        if (expected == null) {
            return vanilla ? "Server resource pack does not match the IGS SHA-1 or pack ID."
                    : "No server download is configured for IGS Resources.";
        }
        var action = received(player, expected);
        if (!vanilla && settings.url().isEmpty()) {
            return action == null ? "No server download is configured for IGS Resources."
                    : "External pack delivery · " + action.name();
        }
        return (vanilla ? "Vanilla download" : "Mod-managed download")
                + " · " + (action == null ? "awaiting player response" : action.name());
    }

    private static UUID expectedPack(ServerPlayer player, PackSettings settings) {
        var vanilla = player.getServer().getServerResourcePack();
        if (vanilla.isPresent()) {
            var pack = vanilla.get();
            return settings.matchesVanilla(pack.id(), pack.hash()) ? pack.id() : null;
        }
        return settings.id();
    }

    private static ServerboundResourcePackPacket.Action received(ServerPlayer player, UUID expected) {
        if (expected == null) return null;
        synchronized (STATUS) {
            var status = STATUS.get(((com.infinitegamingservers.progression.mixin.ConnectionAccess) player.connection).progression$getConnection());
            return status == null ? null : status.get(expected);
        }
    }

}
