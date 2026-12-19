package com.infinitecommunications.chat;

import com.infinitecommunications.chat.client.ChatSettingsScreen;
import com.infinitecommunications.chat.client.ClientEvents;
import com.infinitecommunications.chat.net.ClientNetwork;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(InfiniteCommunicationsChat.MOD_ID)
public final class InfiniteCommunicationsChat {
    public static final String MOD_ID = "infinite_communications_chat";

    public InfiniteCommunicationsChat() {
        if (FMLEnvironment.dist.isClient()) {
            ClientSetup.register();
        }
    }

    private static final class ClientSetup {
        static void register() {
            ModLoadingContext context = ModLoadingContext.get();
            FMLJavaModLoadingContext.get().getModEventBus().addListener((ModConfigEvent.Loading event) -> {
                if (event.getConfig().getSpec() == ChatConfig.SPEC) ChatConfig.migrateTabVisibility();
            });
            context.registerConfig(ModConfig.Type.CLIENT, ChatConfig.SPEC, "infinite-communications-chat-client.toml");
            context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory((game, parent) -> new ChatSettingsScreen(parent)));
            ClientNetwork.register();
            MinecraftForge.EVENT_BUS.register(ClientEvents.class);
        }
    }
}
