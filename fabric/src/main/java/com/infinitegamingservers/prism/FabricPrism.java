package com.infinitegamingservers.prism;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class FabricPrism implements DedicatedServerModInitializer {
    @Override
    public void onInitializeServer() {
        FabricLoader loader = FabricLoader.getInstance();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> Prism.commands(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> Prism.start(server, loader.getConfigDir(), loader::isModLoaded));
        ServerTickEvents.END_SERVER_TICK.register(server -> Prism.tick());
        ServerLifecycleEvents.SERVER_STOPPING.register(Prism::stop);
    }
}
