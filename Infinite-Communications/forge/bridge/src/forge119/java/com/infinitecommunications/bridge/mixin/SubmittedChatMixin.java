package com.infinitecommunications.bridge.mixin;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Forge 43 submits both chat decorator branches to the common pool. Queue those
 * suppliers on the server executor so moderation, player reads and message
 * decoration run on the game thread. The caller still receives a future.
 */
@Mixin(targets = "net.minecraftforge.common.ForgeHooks$1", remap = false)
abstract class SubmittedChatMixin {
    @Redirect(method = {"decorate", "m_236961_", "m_243107_"}, require = 2,
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;)Ljava/util/concurrent/CompletableFuture;"))
    private <T> CompletableFuture<T> infinite_communications_bridge$submit(Supplier<T> task) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.isRunning()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Server is stopping"));
        }
        return CompletableFuture.supplyAsync(task, server);
    }
}
