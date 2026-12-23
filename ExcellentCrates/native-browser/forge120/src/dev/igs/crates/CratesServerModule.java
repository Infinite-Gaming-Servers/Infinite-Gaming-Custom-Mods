package dev.igs.crates;

import dev.igs.crates.admission.ForgeStartup;
import dev.igs.crates.preview.ForgePreview;
import net.minecraft.commands.Commands;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;

/** Dedicated server entrypoint for previews, key management and opt-in ledger play. */
@Mod("igs_crates")
public final class CratesServerModule {
    public CratesServerModule(){
        if(FMLEnvironment.dist!=Dist.DEDICATED_SERVER)return;
        var discovered=FMLLoader.getLoadingModList();
        LaunchGuard.require(FMLLoader.versionInfo(),Runtime.version().feature(),discovered==null||discovered.getModFileById("igs_excellentcrates_preview")!=null);
        bindReadOnly(MinecraftForge.EVENT_BUS,new ForgePreview());
    }
    static void bindReadOnly(IEventBus bus,ForgePreview browser){
        bus.addListener(EventPriority.LOWEST,false,RegisterCommandsEvent.class,e->registerReadOnly(browser,e));
        bus.addListener(EventPriority.NORMAL,false,ServerStartedEvent.class,e->{
            ForgeStartup.recordStartup(e.getServer());
            browser.start(e.getServer());
        });
        bus.addListener(EventPriority.NORMAL,false,net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class,e->{
            if(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) browser.recover(player);
        });
        bus.addListener(EventPriority.NORMAL,false,ServerStoppingEvent.class,e->browser.stop(e.getServer()));
    }
    static void registerReadOnly(ForgePreview browser,RegisterCommandsEvent e){
        if(e.getCommandSelection()==Commands.CommandSelection.DEDICATED)browser.registerCurrent(e.getDispatcher());
    }
}
