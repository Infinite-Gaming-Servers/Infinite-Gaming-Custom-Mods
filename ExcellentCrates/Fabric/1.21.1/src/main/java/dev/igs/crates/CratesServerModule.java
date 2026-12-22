package dev.igs.crates;

import dev.igs.crates.admission.FabricStart;
import dev.igs.crates.preview.FabricPreview;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.class_2960;

/** Sole server entrypoint. Opens no network/SQL service and registers no granting or mutating command. */
public final class CratesServerModule implements DedicatedServerModInitializer {
    private static final class_2960 AFTER_DEFAULT=class_2960.method_60655("igs_crates","read_only_commands");
    private final FabricPreview browser=new FabricPreview();
    @Override public void onInitializeServer(){
        ServerLifecycleEvents.SERVER_STARTED.register(s->{
            FabricStart.recordStartup(s);
            browser.start(s);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(browser::stop);
        CommandRegistrationCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE,AFTER_DEFAULT);
        CommandRegistrationCallback.EVENT.register(AFTER_DEFAULT,(d,r,env)->browser.registerCurrent(d));
    }
}
