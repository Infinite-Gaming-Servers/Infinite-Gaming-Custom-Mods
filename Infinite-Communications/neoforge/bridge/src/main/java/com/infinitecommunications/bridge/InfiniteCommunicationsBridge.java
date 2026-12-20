package com.infinitecommunications.bridge;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.infinitecommunications.bridge.config.BridgeConfig;
import com.infinitecommunications.bridge.discord.DiscordLogs;
import com.infinitecommunications.bridge.i18n.Lang;
import com.infinitecommunications.bridge.minecraft.GameEvents;
import com.infinitecommunications.bridge.platform.Platform;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.infinitecommunications.bridge.util.Text;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@Mod(InfiniteCommunicationsBridge.MOD_ID)
public final class InfiniteCommunicationsBridge {

    public static final String MOD_ID = "infinite_communications_bridge";
    private static final String CONFIG_FILE = "infinite-communications-bridge.toml";

    public InfiniteCommunicationsBridge(IEventBus modBus, ModContainer container) {
        Platform.initialize(FMLPaths.CONFIGDIR.get(), id -> ModList.get().isLoaded(id));
        migrateConfig(Platform.configDirectory(), "infinite_communications_bridge.toml");
        container.registerConfig(ModConfig.Type.COMMON, BridgeConfig.SPEC, CONFIG_FILE);
        modBus.addListener(ChatTabs::register);
        NeoForge.EVENT_BUS.register(GameEvents.class);
        NeoForge.EVENT_BUS.addListener(InfiniteCommunicationsBridge::onServerStarting);
        NeoForge.EVENT_BUS.addListener(InfiniteCommunicationsBridge::onServerStarted);
        NeoForge.EVENT_BUS.addListener(InfiniteCommunicationsBridge::onServerStopping);
    }

    private static void migrateConfig(Path configDir, String legacyFile) {
        Path legacy = configDir.resolve(legacyFile);
        Path current = configDir.resolve(CONFIG_FILE);
        if (Files.exists(current) || !Files.exists(legacy)) {
            return;
        }
        try {
            Files.copy(legacy, current);
        } catch (IOException e) {
            throw new IllegalStateException("Could not migrate config " + legacy + " to " + current, e);
        }
    }

    private static void onServerStarting(ServerStartingEvent event) {
        Bridge.start(event.getServer());
    }

    private static void onServerStarted(ServerStartedEvent event) {
        Bridge bridge = Bridge.get();
        if (bridge != null && BridgeConfig.STATUS_SERVER.get()) {
            // Le bot se connecte en arriere-plan : on attend qu'il soit pret (30 s max) pour annoncer le demarrage.
            Thread announcer = new Thread(() -> {
                for (int i = 0; i < 30 && !bridge.discord().isReady() && !bridge.isStopping(); i++) {
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                announceServer(bridge, Lang.get("discord.status.started", "server", serverLabel()), true, false);
            }, "Infinite Communications Bridge - Announce");
            announcer.setDaemon(true);
            announcer.start();
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        Bridge bridge = Bridge.get();
        if (bridge != null && BridgeConfig.STATUS_SERVER.get()) {
            announceServer(bridge, Lang.get("discord.status.stopped", "server", serverLabel()), false, true);
        }
        Bridge.stop();
    }

    private static void announceServer(Bridge bridge, String message, boolean online, boolean blocking) {
        if (!BridgeConfig.isRichPresentation()) {
            if (blocking) {
                bridge.discord().sendChatBlocking(message);
            } else {
                bridge.discord().sendChat(message);
            }
            return;
        }
        var embed = DiscordLogs.serverStatus(message, online);
        if (blocking) {
            bridge.discord().sendChatEmbedBlocking(embed);
        } else {
            bridge.discord().sendChatEmbed(embed);
        }
    }

    private static String serverLabel() {
        String name = BridgeConfig.SERVER_NAME.get();
        return Text.forDiscord(name.isBlank() ? BridgeConfig.SERVER_ID.get() : name);
    }
}
