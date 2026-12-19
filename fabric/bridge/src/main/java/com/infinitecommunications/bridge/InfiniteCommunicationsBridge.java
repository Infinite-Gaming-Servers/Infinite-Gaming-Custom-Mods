package com.infinitecommunications.bridge;

import com.infinitecommunications.bridge.config.BridgeConfig;
import com.infinitecommunications.bridge.discord.DiscordLogs;
import com.infinitecommunications.bridge.i18n.Lang;
import com.infinitecommunications.bridge.minecraft.GameEvents;
import com.infinitecommunications.bridge.platform.Platform;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.infinitecommunications.bridge.util.Text;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class InfiniteCommunicationsBridge implements ModInitializer {
    public static final String MOD_ID = "infinite_communications_bridge";

    @Override
    public void onInitialize() {
        FabricLoader loader = FabricLoader.getInstance();
        Platform.initialize(loader.getConfigDir(), loader::isModLoaded);
        BridgeConfig.SPEC.load(loader.getConfigDir().resolve("infinite-communications-bridge.toml"));
        ChatTabs.register();
        GameEvents.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (Bridge.start(server)) {
                onServerStarted();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            try {
                onServerStopping();
            } finally {
                Bridge.stop(server);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(Bridge::stop);
    }

    private static void onServerStarted() {
        Bridge bridge = Bridge.get();
        if (bridge != null && BridgeConfig.STATUS_SERVER.get()) {
            Thread announcer = new Thread(() -> {
                for (int i = 0; i < 30 && !bridge.discord().isReady() && !bridge.isStopping(); i++) {
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (!bridge.isStopping()) {
                    announceServer(bridge, true);
                }
            }, "Infinite Communications Bridge - Announce");
            announcer.setDaemon(true);
            announcer.start();
        }
    }

    private static void onServerStopping() {
        Bridge bridge = Bridge.get();
        if (bridge != null && BridgeConfig.STATUS_SERVER.get()) {
            announceServer(bridge, false);
        }
    }

    private static void announceServer(Bridge bridge, boolean online) {
        String name = BridgeConfig.SERVER_NAME.get();
        String label = Text.forDiscord(name.isBlank() ? BridgeConfig.SERVER_ID.get() : name);
        String message = Lang.get(online ? "discord.status.started" : "discord.status.stopped", "server", label);
        if (BridgeConfig.isRichPresentation()) {
            var embed = DiscordLogs.serverStatus(message, online);
            if (online) {
                bridge.discord().sendChatEmbed(embed);
            } else {
                bridge.discord().sendChatEmbedBlocking(embed);
            }
        } else if (online) {
            bridge.discord().sendChat(message);
        } else {
            bridge.discord().sendChatBlocking(message);
        }
    }
}
