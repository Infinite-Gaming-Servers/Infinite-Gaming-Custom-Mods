package com.infinitecommunications.chat.mixin;

import com.infinitecommunications.chat.ChatConfig;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.player.ProfileKeyPair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Chat non signalable : sur un serveur qui n'exige pas la signature des messages, la cle de signature n'est pas
 * transmise, donc aucun message ne peut etre signale a Mojang. Sur un serveur qui l'exige, rien ne change (le
 * joueur ne pourrait plus ecrire).
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    @Shadow
    private boolean enforcesSecureChat() {
        throw new AssertionError("Mixin shadow");
    }

    @Inject(method = "setKeyPair", at = @At("HEAD"), cancellable = true)
    private void infinite_communications_chat$keepUnsigned(ProfileKeyPair keyPair, CallbackInfo ci) {
        if (ChatConfig.UNSIGNED_CHAT.get() && !enforcesSecureChat()) {
            ci.cancel();
        }
    }

    @Redirect(method = "handleServerData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/ToastComponent;addToast(Lnet/minecraft/client/gui/components/toasts/Toast;)V"))
    private void infinite_communications_chat$hideUnsecureWarning(ToastComponent toasts, Toast toast) {
        if (!ChatConfig.HIDE_UNSECURE_WARNING.get()) {
            toasts.addToast(toast);
        }
    }
}
