package com.infinitecommunications.bridge.mixin;

import java.util.UUID;

import com.infinitecommunications.bridge.compat.LuckPermsHook;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Message d'equipe FTB Teams : pendant sa diffusion aux membres, on retient qui l'a ecrit, pour que la ligne
 * arrive dans l'onglet Equipe d'InfiniteCommunicationsChat (voir ServerPlayerChatMixin). Sans FTB Teams, ignore.
 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbteams.data.AbstractTeam", remap = false)
public abstract class FtbTeamMessageMixin {

    @ModifyArg(method = "sendMessage(Ljava/util/UUID;Lnet/minecraft/network/chat/Component;)V",
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/network/chat/MutableComponent;append(Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/MutableComponent;"),
            index = 0, require = 0)
    private Component infinite_communications_bridge$decorateTeamSender(Component name, @Local(argsOnly = true) UUID sender) {
        return LuckPermsHook.rank(sender).decorate(name);
    }

    @Inject(method = "sendMessage(Ljava/util/UUID;Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"),
            require = 0)
    private void infinite_communications_bridge$beginTeamMessage(UUID from, Component text, CallbackInfo ci) {
        ChatTabs.beginTeamMessage(from);
    }

    @Inject(method = "sendMessage(Ljava/util/UUID;Lnet/minecraft/network/chat/Component;)V", at = @At("RETURN"),
            require = 0)
    private void infinite_communications_bridge$endTeamMessage(UUID from, Component text, CallbackInfo ci) {
        ChatTabs.endTeamMessage();
    }
}
