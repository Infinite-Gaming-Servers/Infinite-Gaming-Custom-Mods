package com.infinitegamingservers.reference

import java.util.UUID

abstract class PlayerFactory {
    abstract fun getPlayer(uniqueId: UUID): Player?
    abstract fun getPlayers(): List<Player>
}
