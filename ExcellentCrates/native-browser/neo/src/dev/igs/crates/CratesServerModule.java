package dev.igs.crates;

import dev.igs.crates.admission.NeoStartup;
import dev.igs.crates.preview.NeoPreview;
import net.minecraft.commands.Commands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Dedicated server entrypoint for previews, key management and opt-in ledger play. */
@Mod(value="igs_crates",dist=Dist.DEDICATED_SERVER)
public final class CratesServerModule {
    public CratesServerModule(){
        LaunchGuard.require(FMLLoader.versionInfo(),Runtime.version().feature());
        bindReadOnly(NeoForge.EVENT_BUS,new NeoPreview());
    }
    static void bindReadOnly(IEventBus bus,NeoPreview browser){
        bus.addListener(EventPriority.LOWEST,RegisterCommandsEvent.class,e->{
            if(e.getCommandSelection()==Commands.CommandSelection.DEDICATED)browser.registerCurrent(e.getDispatcher());
        });
        bus.addListener(ServerStartedEvent.class,e->{
            NeoStartup.recordStartup(e.getServer());
            browser.start(e.getServer());
        });
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class,e->{
            if(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) browser.recover(player);
        });
        bus.addListener(ServerStoppingEvent.class,e->browser.stop(e.getServer()));
    }
}
