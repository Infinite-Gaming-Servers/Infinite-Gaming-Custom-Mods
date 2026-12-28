package com.infinitegamingservers.reference

import java.util.UUID

class PlayerGreetingService(private val playerFactory: PlayerFactory) {
    fun greetPlayer(uniqueId: UUID): Boolean {
        val player = playerFactory.getPlayer(uniqueId) ?: return false
        player.sendMessage("Welcome to Infinite Gaming, ${player.name}!")
        return true
    }

    fun onlinePlayerNames(): List<String> =
        playerFactory.getPlayers().map { it.name }.sorted()
}
