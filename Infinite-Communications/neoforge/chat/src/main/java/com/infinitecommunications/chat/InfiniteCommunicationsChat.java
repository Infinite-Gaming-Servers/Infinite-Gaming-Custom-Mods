package com.infinitecommunications.chat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.infinitecommunications.chat.client.ChatSettingsScreen;
import com.infinitecommunications.chat.client.ClientEvents;
import com.infinitecommunications.chat.net.ClientNetwork;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/** Chat a onglets d'Infinite. Mod client : sur un serveur sans InfiniteCommunicationsBridge, le chat reste celui de Minecraft. */
@Mod(value = InfiniteCommunicationsChat.MOD_ID, dist = Dist.CLIENT)
public final class InfiniteCommunicationsChat {

    public static final String MOD_ID = "infinite_communications_chat";
    private static final String CONFIG_FILE = "infinite-communications-chat-client.toml";

    public InfiniteCommunicationsChat(IEventBus modBus, ModContainer container) {
        migrateConfig(FMLPaths.CONFIGDIR.get(), "infinite_communications_chat-client.toml");
        modBus.addListener((ModConfigEvent.Loading event) -> {
            if (event.getConfig().getSpec() == ChatConfig.SPEC) ChatConfig.migrateTabVisibility();
        });
        container.registerConfig(ModConfig.Type.CLIENT, ChatConfig.SPEC, CONFIG_FILE);
        // Reglages accessibles depuis le menu des mods.
        container.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory) (mod, parent) -> new ChatSettingsScreen(parent));
        modBus.addListener(ClientNetwork::register);
        NeoForge.EVENT_BUS.register(ClientEvents.class);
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

    /** Ecran des reglages (bouton roue dentee de la barre d'onglets). */
    public static Screen settingsScreen(Screen parent) {
        return new ChatSettingsScreen(parent);
    }
}
