package com.infinitegamingservers.reference

import java.util.UUID

private class FakePlayer(override val uniqueId: UUID, override val name: String) : Player {
    val messages = mutableListOf<String>()

    override fun sendMessage(message: String) {
        messages.add(message)
    }
}

private class FakePlayerFactory(private val players: List<FakePlayer>) : PlayerFactory() {
    override fun getPlayer(uniqueId: UUID): Player? = players.find { it.uniqueId == uniqueId }
    override fun getPlayers(): List<Player> = players.toList()
}

fun main() {
    val alex = FakePlayer(UUID(0, 1), "Alex")
    val blake = FakePlayer(UUID(0, 2), "Blake")
    val service = PlayerGreetingService(FakePlayerFactory(listOf(blake, alex)))

    check(service.onlinePlayerNames() == listOf("Alex", "Blake"))
    check(!service.greetPlayer(UUID(0, 3)))
    check(alex.messages.isEmpty() && blake.messages.isEmpty())
    check(service.greetPlayer(alex.uniqueId))
    check(alex.messages == listOf("Welcome to Infinite Gaming, Alex!"))
    check(blake.messages.isEmpty())
    check(PlayerGreetingService(FakePlayerFactory(emptyList())).onlinePlayerNames().isEmpty())

    println("7 pure Kotlin factory assertions passed")
}
