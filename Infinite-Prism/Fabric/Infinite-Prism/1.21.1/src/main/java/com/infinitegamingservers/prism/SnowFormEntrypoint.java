package com.infinitegamingservers.prism;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Fabric-only lifecycle. Never participates in Prism mutation or ClearLag commands. */
public final class SnowFormEntrypoint implements DedicatedServerModInitializer {
    @Override public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(SnowFormAudit::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(SnowFormAudit::stop);
    }
}
