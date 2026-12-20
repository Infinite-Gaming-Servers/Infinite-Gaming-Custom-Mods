package com.infinitecommunications.bridge.mixin;

import java.util.UUID;

import com.infinitecommunications.bridge.compat.LuckPermsHook;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Message d'equipe FTB Teams : pendant sa diffusion aux membres, on retient qui l'a ecrit, pour que la ligne
 * arrive dans l'onglet Equipe d'Infinite Communications Chat (voir ServerPlayerChatMixin). Sans FTB Teams, ignore.
 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbteams.data.AbstractTeam", remap = false)
public abstract class FtbTeamMessageMixin {

    @ModifyExpressionValue(method = "sendMessage(Ljava/util/UUID;Lnet/minecraft/network/chat/Component;)V",
            at = @At(value = "INVOKE",
                    target = "Ldev/ftb/mods/ftbteams/data/TeamManagerImpl;getPlayerName(Ljava/util/UUID;)Lnet/minecraft/network/chat/Component;"),
            require = 0)
    private Component infinite_communications_bridge$decorateTeamSender(Component name, @Local(argsOnly = true) UUID sender) {
        return LuckPermsHook.rank(sender).decorate(name);
    }

    @Inject(target = @Desc(value = "sendMessage", args = {UUID.class, Component.class}), at = @At("HEAD"),
            require = 0)
    private void infinite_communications_bridge$beginTeamMessage(UUID from, Component text, CallbackInfo ci) {
        ChatTabs.beginTeamMessage(from);
    }

    @Inject(target = @Desc(value = "sendMessage", args = {UUID.class, Component.class}), at = @At("RETURN"),
            require = 0)
    private void infinite_communications_bridge$endTeamMessage(UUID from, Component text, CallbackInfo ci) {
        ChatTabs.endTeamMessage();
    }
}
