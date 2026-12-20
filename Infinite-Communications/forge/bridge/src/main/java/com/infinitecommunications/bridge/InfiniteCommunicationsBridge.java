package com.infinitecommunications.bridge;


import com.infinitecommunications.bridge.config.BridgeConfig;
import com.infinitecommunications.bridge.discord.DiscordLogs;
import com.infinitecommunications.bridge.i18n.Lang;
import com.infinitecommunications.bridge.minecraft.GameEvents;
import com.infinitecommunications.bridge.platform.Platform;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.infinitecommunications.bridge.util.Text;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;

@Mod(InfiniteCommunicationsBridge.MOD_ID)
public final class InfiniteCommunicationsBridge {

    public static final String MOD_ID = "infinite_communications_bridge";
    private static final String CONFIG_FILE = "infinite-communications-bridge.toml";

    public InfiniteCommunicationsBridge() {
        Platform.initialize(FMLPaths.CONFIGDIR.get(), id -> ModList.get().isLoaded(id));
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, BridgeConfig.SPEC, CONFIG_FILE);
        ChatTabs.register();
        MinecraftForge.EVENT_BUS.register(GameEvents.class);
        MinecraftForge.EVENT_BUS.addListener(InfiniteCommunicationsBridge::onServerStarting);
        MinecraftForge.EVENT_BUS.addListener(InfiniteCommunicationsBridge::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(InfiniteCommunicationsBridge::onServerStopping);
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
