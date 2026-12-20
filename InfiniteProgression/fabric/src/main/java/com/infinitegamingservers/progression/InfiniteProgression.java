package com.infinitegamingservers.progression;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.storage.LevelResource;

public final class InfiniteProgression implements ModInitializer {
    public static final String ID = "infinite_progression";
    private ProgressionServer service;

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            var loader = FabricLoader.getInstance();
            service = new ProgressionServer(server, loader.getConfigDir().resolve(ID),
                    loader.isModLoaded("ftbchunks"), player -> {});
            service.startNetwork(server.getWorldPath(LevelResource.PLAYER_STATS_DIR));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            if (service != null) service.stopNetwork();
            service = null;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                ProgressionServer.register(dispatcher, () -> service));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (service != null) service.tick();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (service != null) service.login(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (service != null) service.logout(handler.player);
        });
    }
}
