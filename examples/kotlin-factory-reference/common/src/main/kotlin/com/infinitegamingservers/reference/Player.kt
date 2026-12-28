package com.infinitegamingservers.reference

import java.util.UUID

interface Player {
    val uniqueId: UUID
    val name: String

    fun sendMessage(message: String)
}
