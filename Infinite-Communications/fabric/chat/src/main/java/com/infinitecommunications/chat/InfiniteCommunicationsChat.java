package com.infinitecommunications.chat;

import com.infinitecommunications.chat.client.ClientEvents;
import com.infinitecommunications.chat.net.ClientNetwork;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

public final class InfiniteCommunicationsChat implements ClientModInitializer {
    public static final String MOD_ID = "infinite_communications_chat";

    @Override
    public void onInitializeClient() {
        ChatConfig.SPEC.load(FabricLoader.getInstance().getConfigDir()
                .resolve("infinite-communications-chat-client.toml"));
        ChatConfig.migrateTabVisibility();
        ClientNetwork.register();
        ClientEvents.register();
    }
}
