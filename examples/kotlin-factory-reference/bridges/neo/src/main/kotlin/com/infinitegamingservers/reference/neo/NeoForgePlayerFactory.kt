package com.infinitegamingservers.reference.neo

import com.infinitegamingservers.reference.Player
import com.infinitegamingservers.reference.PlayerFactory
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID

internal class NeoForgePlayer(
    private val server: MinecraftServer,
    private val handle: ServerPlayer
) : Player {
    override val uniqueId: UUID
        get() = handle.uuid

    override val name: String
        get() = handle.gameProfile.name

    override fun sendMessage(message: String) {
        check(server.isSameThread) { "Player messages must run on the server thread" }
        if (server.playerList.getPlayer(uniqueId) === handle) {
            handle.sendSystemMessage(Component.literal(message))
        }
    }
}

class NeoForgePlayerFactory(private val server: MinecraftServer) : PlayerFactory() {
    override fun getPlayer(uniqueId: UUID): Player? {
        check(server.isSameThread) { "Player lookup must run on the server thread" }
        return server.playerList.getPlayer(uniqueId)?.let { NeoForgePlayer(server, it) }
    }

    override fun getPlayers(): List<Player> {
        check(server.isSameThread) { "Player lookup must run on the server thread" }
        return server.playerList.players.map { NeoForgePlayer(server, it) }
    }
}
