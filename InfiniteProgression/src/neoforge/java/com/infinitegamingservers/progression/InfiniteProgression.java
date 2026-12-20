package com.infinitegamingservers.progression;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(InfiniteProgression.ID)
public final class InfiniteProgression {
    public static final String ID = "infinite_progression";
    private ProgressionServer service;
    private NicknameRanks nicknameRanks;

    public InfiniteProgression(IEventBus modBus) {
        var events = NeoForge.EVENT_BUS;
        events.addListener((ServerAboutToStartEvent event) -> {
            nicknameRanks = ModList.get().isLoaded("ftbessentials") ? NicknameRanks.find() : null;
            service = new ProgressionServer(event.getServer(), FMLPaths.CONFIGDIR.get().resolve(ID),
                    ModList.get().isLoaded("ftbchunks"), ServerPlayer::refreshDisplayName);
        });
        events.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent event) -> {
            service.startNetwork(event.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_STATS_DIR));
        });
        events.addListener((ServerStoppedEvent event) -> {
            if (service != null) service.stopNetwork();
            service = null;
            nicknameRanks = null;
        });
        events.addListener(EventPriority.LOWEST, (PlayerEvent.NameFormat event) -> {
            if (nicknameRanks != null && event.getEntity() instanceof ServerPlayer player) {
                event.setDisplayname(nicknameRanks.format(player, event.getDisplayname()));
            }
        });
        events.addListener((RegisterCommandsEvent event) -> {
            ProgressionServer.register(event.getDispatcher(), () -> service);
        });
        events.addListener((ServerTickEvent.Post event) -> {
            if (service != null) service.tick();
        });
        events.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (service != null && event.getEntity() instanceof ServerPlayer player) service.login(player);
        });
        events.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (service != null && event.getEntity() instanceof ServerPlayer player) service.logout(player);
        });
    }
}
