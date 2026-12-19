package com.infinitecommunications.bridge.mixin;

import net.minecraft.network.chat.OutgoingPlayerChatMessage;
import net.minecraft.network.chat.PlayerChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Both 1.19.2 message implementations hide the filter mask on the wrapped player message.
@Mixin(OutgoingPlayerChatMessage.NotTracked.class)
public interface UntrackedAccessor {
    @Accessor("message")
    PlayerChatMessage ic$getMessage();
}
