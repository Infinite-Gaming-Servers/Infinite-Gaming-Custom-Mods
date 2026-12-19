package com.infinitecommunications.bridge.mixin;

import java.net.SocketAddress;

import com.infinitecommunications.bridge.Bridge;
import com.infinitecommunications.bridge.compat.LuckPermsHook;
import com.infinitecommunications.bridge.sanction.SanctionService;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.authlib.GameProfile;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Refuse la connexion d'un joueur banni avant qu'il n'entre dans le monde, comme le ban vanilla.
 * Lecture du cache memoire uniquement : aucun acces base sur le thread principal.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {

    @org.spongepowered.asm.mixin.injection.ModifyVariable(
            method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V",
            at = @At("HEAD"), argsOnly = true)
    private Component formatBroadcast(Component message) {
        return LuckPermsHook.systemMessage(message);
    }

    @Inject(method = "canPlayerLogin", at = @At("HEAD"), cancellable = true)
    private void infinite_communications_bridge$checkBan(SocketAddress address, GameProfile profile, CallbackInfoReturnable<Component> cir) {
        Bridge bridge = Bridge.get();
        if (bridge == null || profile.getId() == null) {
            return;
        }
        bridge.cache().activeBan(profile.getId()).ifPresent(ban -> cir.setReturnValue(SanctionService.banScreen(ban)));
    }

    @ModifyArg(method = "placeNewPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"),
            index = 0)
    private Component infinite_communications_bridge$rankJoinMessage(Component message, @Local(argsOnly = true) ServerPlayer player) {
        return LuckPermsHook.decorateAnnouncement(player, message);
    }
}
