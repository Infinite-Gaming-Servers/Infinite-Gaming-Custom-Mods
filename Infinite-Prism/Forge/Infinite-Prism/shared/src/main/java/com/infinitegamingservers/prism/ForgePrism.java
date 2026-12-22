package com.infinitegamingservers.prism;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod(Prism.ID)
public final class ForgePrism {
    public ForgePrism() {
        var events = MinecraftForge.EVENT_BUS;
        events.addListener((RegisterCommandsEvent event) -> Prism.commands(event.getDispatcher()));
        events.addListener((ServerStartedEvent event) -> SnowFadeAudit.start(event.getServer()));
        events.addListener((ServerStartedEvent event) -> CropGrowthAudit.start(event.getServer()));
        events.addListener((ServerStoppingEvent event) -> SnowFadeAudit.stop(event.getServer()));
        events.addListener((ServerStoppingEvent event) -> CropGrowthAudit.stop(event.getServer()));
        events.addListener((ServerStartedEvent event) ->
            Prism.start(event.getServer(), FMLPaths.CONFIGDIR.get(), ModList.get()::isLoaded));
        events.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) Prism.tick();
        });
        events.addListener((ServerStoppingEvent event) -> Prism.stop(event.getServer()));
    }
}
