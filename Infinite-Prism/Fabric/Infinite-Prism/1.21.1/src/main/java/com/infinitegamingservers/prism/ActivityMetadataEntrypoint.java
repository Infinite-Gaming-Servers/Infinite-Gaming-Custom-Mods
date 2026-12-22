package com.infinitegamingservers.prism;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Metadata-only observers. No changes to native results or staff commands. */
public final class ActivityMetadataEntrypoint implements DedicatedServerModInitializer {
    @Override public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SignAudit.start(server);
            InventoryOpenAudit.start(server);
            BlockUseAudit.start(server);
            BucketAudit.start(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            BucketAudit.stop(server);
            BlockUseAudit.stop(server);
            InventoryOpenAudit.stop(server);
            SignAudit.stop(server);
        });
    }
}
