package com.infinitecommunications.bridge.mixin;

import com.infinitecommunications.bridge.minecraft.GameEvents;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
abstract class CommandsMixin {
    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
    private void infiniteCommunications$beforeCommand(ParseResults<CommandSourceStack> parseResults, String input,
                                                      CallbackInfo callback) {
        if (GameEvents.beforeCommand(parseResults)) {
            callback.cancel();
        }
    }
}
