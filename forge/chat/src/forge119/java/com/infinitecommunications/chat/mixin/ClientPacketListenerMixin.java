package com.infinitecommunications.chat.mixin;

import com.infinitecommunications.chat.ChatConfig;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// 1.19.2 negotiates keys at login. Leave its login and signing flow intact.
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    @Redirect(method = "handleServerData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/ToastComponent;addToast(Lnet/minecraft/client/gui/components/toasts/Toast;)V"))
    private void infinite_communications_chat$hideUnsecureWarning(ToastComponent toasts, Toast toast) {
        if (!ChatConfig.HIDE_UNSECURE_WARNING.get()) {
            toasts.addToast(toast);
        }
    }
}
