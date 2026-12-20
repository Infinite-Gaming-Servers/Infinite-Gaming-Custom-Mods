package com.infinitegamingservers.progression;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod(InfiniteProgression.ID)
public final class InfiniteProgression {
    public static final String ID = "infinite_progression";
    private ProgressionServer service;
    private NicknameRanks nicknameRanks;

    public InfiniteProgression() {
        var events = MinecraftForge.EVENT_BUS;
        events.addListener((ServerAboutToStartEvent event) -> {
            nicknameRanks = ModList.get().isLoaded("ftbessentials") ? NicknameRanks.find() : null;
            service = new ProgressionServer(event.getServer(), FMLPaths.CONFIGDIR.get().resolve(ID),
                    ModList.get().isLoaded("ftbchunks"), ServerPlayer::refreshDisplayName);
        });
        events.addListener((ServerStartedEvent event) -> {
            service.startNetwork(event.getServer().getWorldPath(LevelResource.PLAYER_STATS_DIR));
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
        events.addListener((RegisterCommandsEvent event) -> ProgressionServer.register(event.getDispatcher(), () -> service));
        events.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END && service != null) service.tick();
        });
        events.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (service != null && event.getEntity() instanceof ServerPlayer player) service.login(player);
        });
        events.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (service != null && event.getEntity() instanceof ServerPlayer player) service.logout(player);
        });
    }
}
