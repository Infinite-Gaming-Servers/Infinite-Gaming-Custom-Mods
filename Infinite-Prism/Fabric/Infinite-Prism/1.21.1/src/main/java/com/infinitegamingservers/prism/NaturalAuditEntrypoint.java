package com.infinitegamingservers.prism;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Independent, opt-in natural observers. Snow formation has its own entry point. */
public final class NaturalAuditEntrypoint implements DedicatedServerModInitializer {
    @Override public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SnowFadeAudit.start(server);
            IceFormAudit.start(server);
            CropGrowthAudit.start(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            CropGrowthAudit.stop(server);
            IceFormAudit.stop(server);
            SnowFadeAudit.stop(server);
        });
    }
}
