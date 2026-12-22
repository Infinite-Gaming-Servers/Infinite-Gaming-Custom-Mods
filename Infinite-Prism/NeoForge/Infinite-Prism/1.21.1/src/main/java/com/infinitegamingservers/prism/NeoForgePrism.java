package com.infinitegamingservers.prism;

import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(Prism.ID)
public final class NeoForgePrism {
    public NeoForgePrism() {
        var events = NeoForge.EVENT_BUS;
        events.addListener((RegisterCommandsEvent event) -> Prism.commands(event.getDispatcher()));
        events.addListener((ServerStartedEvent event) -> SnowFadeAudit.start(event.getServer()));
        events.addListener((ServerStartedEvent event) -> CropGrowthAudit.start(event.getServer()));
        events.addListener((ServerStoppingEvent event) -> SnowFadeAudit.stop(event.getServer()));
        events.addListener((ServerStoppingEvent event) -> CropGrowthAudit.stop(event.getServer()));
        events.addListener((ServerStartedEvent event) ->
            Prism.start(event.getServer(), FMLPaths.CONFIGDIR.get(), ModList.get()::isLoaded));
        events.addListener((ServerTickEvent.Post event) -> Prism.tick());
        events.addListener((ServerStoppingEvent event) -> Prism.stop(event.getServer()));
    }
}
