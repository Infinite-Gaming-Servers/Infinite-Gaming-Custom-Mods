package com.infinitecommunications.chatplus;

import com.infinitecommunications.chat.client.ClientEvents;
import com.infinitecommunications.chat.client.RoomsUi;
import com.infinitecommunications.chat.tabs.ChatTab;
import com.infinitecommunications.chat.tabs.TabState;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.lwjgl.glfw.GLFW;

@Mod("ic_chatplus")
public final class ChatPlusIntegration {
    public ChatPlusIntegration() {
        if (FMLEnvironment.dist.isClient()) {
            Client.register();
        }
    }

    private static final class Client {
        private static final KeyMapping ROOMS = new KeyMapping("key.ic_chatplus.rooms",
                KeyConflictContext.IN_GAME, KeyModifier.ALT, InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_R, "key.categories.ic_chatplus");

        static void register() {
            var bus = FMLJavaModLoadingContext.get().getModEventBus();
            bus.addListener((RegisterKeyMappingsEvent event) -> event.register(ROOMS));
            bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(Client::install));
        }

        private static void install() {
            // Keep Bridge networking and message classification while ChatPlus owns the chat screen.
            var bus = MinecraftForge.EVENT_BUS;
            bus.unregister(ClientEvents.class);
            bus.addListener(EventPriority.LOWEST, ClientEvents::onChatReceived);
            bus.addListener(ClientEvents::onLoggingIn);
            bus.addListener(ClientEvents::onLoggingOut);
            bus.addListener(ClientEvents::onClientCommands);
            bus.addListener(ClientEvents::onGuiLayerPre);
            bus.addListener(Client::onTick);
            bus.addListener(Client::onOpening);
        }

        private static void onOpening(ScreenEvent.Opening event) {
            if (!(event.getNewScreen() instanceof ChatScreen) || !TabState.isEnabled()) return;
            // A draft from a private room must never populate the normal ChatPlus input.
            if (RoomsUi.isRooms(Minecraft.getInstance().screen)) {
                event.setNewScreen(new ChatScreen(""));
            }
            TabState.select(ChatTab.ALL);
        }

        private static void onTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft game = Minecraft.getInstance();
            while (ROOMS.consumeClick()) {
                if (game.player == null || game.screen != null) continue;
                if (TabState.isEnabled()) {
                    game.setScreen(RoomsUi.create(""));
                } else {
                    game.gui.setOverlayMessage(Component.translatable("ic_chatplus.offline"), false);
                }
            }
        }
    }
}
