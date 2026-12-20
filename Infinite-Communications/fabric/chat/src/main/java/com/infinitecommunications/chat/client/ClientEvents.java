package com.infinitecommunications.chat.client;

import com.infinitecommunications.chat.ChatConfig;
import com.infinitecommunications.chat.mixin.ChatScreenAccessor;
import com.infinitecommunications.chat.net.ClientNetwork;
import com.infinitecommunications.chat.net.TabsProtocol;
import com.infinitecommunications.chat.tabs.Category;
import com.infinitecommunications.chat.tabs.TabState;
import java.util.UUID;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Evenements du jeu : classement des messages, envoi selon l'onglet, barre d'onglets, recherche, frappe. */
public final class ClientEvents {

    /** Intervalle de rappel "en train d'ecrire" (le serveur l'oublie au bout de 6 s). */
    private static final long TYPING_REFRESH_MS = 3000;

    private static EditBox searchBox;
    private static boolean typing;
    private static long typingSentAt;

    public static void register() {
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, bound, time) ->
                onChatReceived(bound, sender == null ? null : sender.getId()));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (TabState.isEnabled() && !overlay) {
                TabState.expect(Category.SYSTEM, "", "");
            }
        });
        ClientSendMessageEvents.ALLOW_CHAT.register(ClientEvents::allowChat);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ClientNetwork.sendReady());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onLoggingOut());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> ServerJoin.register(dispatcher));
        ClientTickEvents.END_CLIENT_TICK.register(client -> onClientTick());
        HudRenderCallback.EVENT.register((graphics, tick) -> {
            if (!RoomsUi.isRooms(Minecraft.getInstance().screen)) {
                TypingIndicator.render(graphics);
                ChatToasts.render(graphics);
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            onScreenInit(screen);
            ScreenEvents.remove(screen).register(ClientEvents::onScreenClosing);
            ScreenEvents.afterRender(screen).register((current, graphics, x, y, tick) -> {
                onScreenRender(current, graphics, x, y);
                HistoryPopup.render(graphics, x, y);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((current, x, y, button) ->
                    !HistoryPopup.click(x, y) && !onMouseClick(current, x, y, button));
            ScreenMouseEvents.allowMouseScroll(screen).register((current, x, y, dx, dy) ->
                    !HistoryPopup.scroll(x, y, dy) && !onMouseScroll(current, x, y, dy));
            ScreenKeyboardEvents.allowKeyPress(screen).register((current, key, scanCode, modifiers) -> {
                if (key == GLFW.GLFW_KEY_ESCAPE && HistoryPopup.isOpen()) {
                    HistoryPopup.close();
                    return false;
                }
                return !onKey(current, key, scanCode);
            });
        });
    }

    private ClientEvents() {
    }

    // ---------------------------------------------------------------- messages recus

    /**
     * Classe chaque message juste avant qu'il n'arrive dans le chat. En priorite la plus basse : si un
     * autre mod annule le message, on n'est pas appele et rien n'est classe a tort.
     */
    private static void onChatReceived(ChatType.Bound bound, UUID senderId) {
        if (!TabState.isEnabled()) {
            return;
        }
        if (bound == null) {
            TabState.expect(Category.SYSTEM, "", "");
        } else if (bound.chatType().is(ChatType.MSG_COMMAND_INCOMING) || bound.chatType().is(ChatType.TEAM_MSG_COMMAND_INCOMING)) {
            TabState.expect(Category.PRIVATE, bound.name().getString(), bound.name().getString());
        } else if (bound.chatType().is(ChatType.MSG_COMMAND_OUTGOING) || bound.chatType().is(ChatType.TEAM_MSG_COMMAND_OUTGOING)) {
            TabState.expect(Category.PRIVATE, bound.targetName().map(Component::getString).orElse(""), "");
        } else {
            // The display name can contain rank prefixes and suffixes. Use the profile name for chat metadata.
            ClientPacketListener connection = Minecraft.getInstance().getConnection();
            var sender = connection == null || senderId == null
                    ? null : connection.getPlayerInfo(senderId);
            String senderName = sender == null ? bound.name().getString() : sender.getProfile().getName();
            TabState.expect(Category.LOCAL, "", senderName);
        }
    }

    // ---------------------------------------------------------------- message envoye

    /** Onglet Staff, canal ou conversation : le message part la-bas plutot que dans le chat public. */
    private static boolean allowChat(String text) {
        if (!TabState.isEnabled()) {
            return true;
        }
        boolean publicChat = false;
        switch (TabState.target()) {
            case STAFF -> {
                ClientNetwork.sendTo(TabsProtocol.CHANNEL_STAFF, text);
            }
            case TEAM -> {
                ClientNetwork.sendTo(TabsProtocol.CHANNEL_TEAM, text);
            }
            case CHANNEL -> {
                ClientNetwork.sendTo(TabsProtocol.CHANNEL_PREFIX + TabState.active().key(), text);
            }
            case CONVERSATION -> {
                ClientPacketListener connection = Minecraft.getInstance().getConnection();
                if (connection != null) {
                    connection.sendCommand("msg " + TabState.active().key() + " " + text);
                }
            }
            case NONE -> {
                // Onglet Prive : rien ne doit partir dans le chat public.
                Minecraft.getInstance().gui.setOverlayMessage(
                        Component.translatable("infinite_communications_chat.private.hint").withStyle(ChatFormatting.YELLOW), false);
            }
            default -> publicChat = true;
        }
        stopTyping();
        return publicChat;
    }

    // ---------------------------------------------------------------- connexion

    private static void onLoggingOut() {
        TabState.disable();
        ChatHeads.clear();
        typing = false;
    }

    // ---------------------------------------------------------------- ecran du chat

    /** Touche du chat : l'ecran facon Discord s'ouvre a la place du chat habituel si le joueur l'a choisi. */
    private static void onScreenInit(Screen current) {
        if (!(current instanceof ChatScreen screen)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        TabState.reapplySettings();
        Drafts.onOpen(screen);
        if (screen.getClass() == ChatScreen.class && ChatConfig.ROOMS_VIEW.get() && TabState.isEnabled()
                && ((ChatScreenAccessor) screen).infinite_communications_chat$initial().isEmpty()) {
            mc.tell(() -> {
                if (mc.screen == screen && TabState.isEnabled() && ChatConfig.ROOMS_VIEW.get()) {
                    mc.setScreen(RoomsUi.create(((ChatScreenAccessor) screen).infinite_communications_chat$input().getValue()));
                }
            });
        }
        searchBox = new EditBox(mc.font, 2, TabBar.top(screen.height) - TabBar.HEIGHT - 2, 160, TabBar.HEIGHT,
                Component.translatable("infinite_communications_chat.search"));
        searchBox.setHint(Component.translatable("infinite_communications_chat.search.hint"));
        searchBox.setMaxLength(64);
        searchBox.setResponder(TabState::setSearch);
        searchBox.setVisible(false);
        Screens.getButtons(screen).add(searchBox);
    }

    private static void onScreenClosing(Screen current) {
        if (current instanceof ChatScreen screen) {
            Drafts.onClose(screen);
            EmojiPicker.close();
            MessageMenu.close();
            closeSearch(null);
            stopTyping();
        }
    }

    private static void onScreenRender(Screen current, GuiGraphics graphics, int mouseX, int mouseY) {
        if (current instanceof ChatScreen screen && TabState.isEnabled()) {
            TabBar.render(graphics, screen.width, screen.height, mouseX, mouseY);
            ChatOverlay.render(graphics, screen.height, mouseX, mouseY);
            EmojiPicker.render(graphics, screen.width, screen.height, mouseX, mouseY);
            MessageMenu.render(graphics, mouseX, mouseY);
            if (RoomsUi.installed()) {
                ViewSwitch.render(graphics, 2, 2, mouseX, mouseY);
                if (ViewSwitch.contains(2, 2, mouseX, mouseY)) {
                    graphics.renderTooltip(Minecraft.getInstance().font,
                            Component.translatable("infinite_communications_chat.rooms.to_rooms"), mouseX, mouseY);
                }
            }
        }
    }

    private static boolean onMouseClick(Screen current, double mouseX, double mouseY, int button) {
        if (!(current instanceof ChatScreen screen) || !TabState.isEnabled()) {
            return false;
        }
        if (button == 0 && RoomsUi.installed() && ViewSwitch.contains(2, 2, mouseX, mouseY)) {
            ViewSwitch.toRooms(((ChatScreenAccessor) screen).infinite_communications_chat$input().getValue());
            return true;
        }
        // Menu ouvert : le clic le ferme (et lance l'action touchee).
        if (MessageMenu.click(mouseX, mouseY)) {
            return true;
        }
        // Le bouton du selecteur le referme lui-meme : ne pas le fermer d'abord comme un clic exterieur.
        if (button == 0 && EmojiPicker.isOpen() && !TabBar.isEmojiButton(mouseX, mouseY)
                && EmojiPicker.click(screen, mouseX, mouseY)) {
            return true;
        }
        if (button == 0 && ChatOverlay.click(mouseX, mouseY)) {
            return true;
        }
        if ((button == 0 || button == 1)
                && TabBar.click(mouseX, mouseY, button)) {
            return true;
        } else if (button == 1 && MessageMenu.open(screen, mouseX, mouseY)) {
            return true;
        }
        return false;
    }

    private static boolean onMouseScroll(Screen current, double mouseX, double mouseY, double deltaY) {
        return current instanceof ChatScreen && EmojiPicker.scroll(mouseX, mouseY, deltaY);
    }

    /**
     * Ctrl+Tab / Ctrl+Maj+Tab : onglet suivant / precedent. Ctrl+F : rechercher dans l'onglet. Pendant une
     * recherche, Entree garde le resultat et rend la main a la saisie, Echap annule la recherche.
     */
    private static boolean onKey(Screen current, int key, int scanCode) {
        if (!(current instanceof ChatScreen screen)) {
            return false;
        }
        // Minecraft teste la position de la touche sur un clavier QWERTY : sur AZERTY, son Ctrl+A est le Ctrl+Q.
        if (Screen.hasControlDown() && !Screen.hasShiftDown() && !Screen.hasAltDown()
                && "a".equalsIgnoreCase(GLFW.glfwGetKeyName(key, scanCode))
                && screen.getFocused() instanceof EditBox box) {
            box.moveCursorToEnd(false);
            box.setHighlightPos(0);
            return true;
        }
        if (!TabState.isEnabled()) {
            return false;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && EmojiPicker.isOpen()) {
            EmojiPicker.close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && MessageMenu.isOpen()) {
            MessageMenu.close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB && Screen.hasControlDown()) {
            TabState.cycle(Screen.hasShiftDown() ? -1 : 1);
            return true;
        } else if (key == GLFW.GLFW_KEY_F && Screen.hasControlDown()) {
            if (searchBox != null) {
                if (searchBox.isVisible()) {
                    closeSearch(screen);
                } else {
                    searchBox.setVisible(true);
                    screen.setFocused(searchBox);
                }
            }
            return true;
        } else if (searchBox != null && searchBox.isVisible() && screen.getFocused() == searchBox) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                closeSearch(screen);
                return true;
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                screen.setFocused(((ChatScreenAccessor) screen).infinite_communications_chat$input());
                return true;
            }
        }
        return false;
    }

    private static void closeSearch(ChatScreen screen) {
        if (searchBox == null) {
            return;
        }
        searchBox.setValue("");
        searchBox.setVisible(false);
        TabState.setSearch("");
        if (screen != null) {
            screen.setFocused(((ChatScreenAccessor) screen).infinite_communications_chat$input());
        }
    }

    // ---------------------------------------------------------------- "est en train d'ecrire"

    private static void onClientTick() {
        if (!TabState.typingEnabled() || !ChatConfig.SEND_TYPING.get()) {
            return;
        }
        boolean now = false;
        if (Minecraft.getInstance().screen instanceof ChatScreen screen) {
            String value = ((ChatScreenAccessor) screen).infinite_communications_chat$input().getValue();
            TabState.Target target = TabState.target();
            now = !value.isBlank() && !value.startsWith("/")
                    && (target == TabState.Target.GLOBAL || target == TabState.Target.LOCAL);
        } else if (RoomsUi.isRooms(Minecraft.getInstance().screen)) {
            now = !RoomsUi.typingText(Minecraft.getInstance().screen).isBlank();
        }
        long time = System.currentTimeMillis();
        if (now && (!typing || time - typingSentAt > TYPING_REFRESH_MS)) {
            ClientNetwork.sendTyping(true);
            typingSentAt = time;
            typing = true;
        } else if (!now && typing) {
            stopTyping();
        }
    }

    private static void stopTyping() {
        if (typing) {
            typing = false;
            ClientNetwork.sendTyping(false);
        }
    }
}
