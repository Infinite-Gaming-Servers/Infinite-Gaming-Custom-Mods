package com.infinitecommunications.chat.net;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import com.infinitecommunications.chat.client.ChannelsScreen;
import com.infinitecommunications.chat.client.StaffPanelScreen;
import com.infinitecommunications.chat.tabs.Category;
import com.infinitecommunications.chat.tabs.TabState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** Echanges avec Infinite Communications Bridge. Les paquets sont optionnels : sans le bridge, rien ne change. */
public final class ClientNetwork {

    private ClientNetwork() {
    }

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(TabsProtocol.NAMESPACE, "tabs"), () -> TabsProtocol.VERSION,
            NetworkRegistry.acceptMissingOr(TabsProtocol.VERSION), NetworkRegistry.acceptMissingOr(TabsProtocol.VERSION));

    public static void register() {
        toClient(0, TabsProtocol.Hello.class, TabsProtocol.Hello.STREAM_CODEC, TabState::enable);
        toClient(1, TabsProtocol.Servers.class, TabsProtocol.Servers.STREAM_CODEC,
                payload -> TabState.updateServers(payload.servers()));
        toClient(2, TabsProtocol.Channels.class, TabsProtocol.Channels.STREAM_CODEC, payload -> {
            TabState.updateChannels(payload.channels());
            ChannelsScreen screen = ChannelsScreen.current();
            if (screen != null) {
                screen.refreshSoon();
            }
        });
        toClient(3, TabsProtocol.Line.class, TabsProtocol.Line.STREAM_CODEC, ClientNetwork::onLine);
        toClient(4, TabsProtocol.TypingState.class, TabsProtocol.TypingState.STREAM_CODEC,
                payload -> TabState.onTyping(payload.name(), payload.typing(), payload.remote()));
        toServer(5, TabsProtocol.Ready.class, TabsProtocol.Ready.STREAM_CODEC);
        toServer(6, TabsProtocol.Scope.class, TabsProtocol.Scope.STREAM_CODEC);
        toServer(7, TabsProtocol.Send.class, TabsProtocol.Send.STREAM_CODEC);
        toServer(8, TabsProtocol.Typing.class, TabsProtocol.Typing.STREAM_CODEC);
        toClient(9, TabsProtocol.Reaction.class, TabsProtocol.Reaction.STREAM_CODEC,
                payload -> TabState.onReaction(payload.key(), payload.emoji(), payload.reactor(), payload.add()));
        toServer(10, TabsProtocol.React.class, TabsProtocol.React.STREAM_CODEC);
        toClient(11, TabsProtocol.RemotePlayers.class, TabsProtocol.RemotePlayers.STREAM_CODEC,
                payload -> TabState.updateRemotePlayers(payload.names()));
        toClient(12, TabsProtocol.ChannelDirectory.class, TabsProtocol.ChannelDirectory.STREAM_CODEC, payload -> {
            ChannelsScreen screen = ChannelsScreen.current();
            if (screen != null) {
                screen.onDirectory(payload);
            }
        });
        toServer(13, TabsProtocol.ChannelsRequest.class, TabsProtocol.ChannelsRequest.STREAM_CODEC);
        toServer(14, TabsProtocol.PanelRequest.class, TabsProtocol.PanelRequest.STREAM_CODEC);
        toServer(15, TabsProtocol.PanelAction.class, TabsProtocol.PanelAction.STREAM_CODEC);
        toClient(16, TabsProtocol.PanelData.class, TabsProtocol.PanelData.STREAM_CODEC, payload -> {
            StaffPanelScreen screen = StaffPanelScreen.current();
            if (screen != null) {
                screen.onData(payload);
            }
        });
        toClient(18, TabsProtocol.Punishments.class, TabsProtocol.Punishments.STREAM_CODEC, payload -> {
            StaffPanelScreen screen = StaffPanelScreen.current();
            if (screen != null) {
                screen.onPunishments(payload);
            }
        });
        toClient(19, TabsProtocol.StaffDetails.class, TabsProtocol.StaffDetails.STREAM_CODEC, payload -> {
            if (Minecraft.getInstance().screen instanceof com.infinitecommunications.chat.client.StaffDesk screen) screen.receive(payload);
        });
        toClient(17, TabsProtocol.Pinned.class, TabsProtocol.Pinned.STREAM_CODEC,
                payload -> TabState.updatePinned(payload.lines()));
    }

    private static <T> void toServer(int id, Class<T> type, PacketCodec<T> codec) {
        CHANNEL.messageBuilder(type, id, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> codec.encode(buffer, message)).decoder(codec::decode)
                .consumerMainThread((message, context) -> {}).add();
    }

    private static <T> void toClient(int id, Class<T> type, PacketCodec<T> codec, Consumer<T> handler) {
        CHANNEL.messageBuilder(type, id, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> codec.encode(buffer, message)).decoder(codec::decode)
                .consumerMainThread((message, context) -> handler.accept(message)).add();
    }

    private static boolean connected() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && CHANNEL.isRemotePresent(connection.getConnection());
    }

    private static void onLine(TabsProtocol.Line line) {
        String channel = line.channel();
        Category category;
        String key = "";
        if (channel.startsWith(TabsProtocol.CHANNEL_PREFIX)) {
            category = Category.CHANNEL;
            key = channel.substring(TabsProtocol.CHANNEL_PREFIX.length());
            if (key.startsWith("@")) TabState.rememberDirectServer(key.substring(1));
        } else {
            category = switch (channel) {
                case TabsProtocol.CHANNEL_GLOBAL -> Category.REMOTE;
                case TabsProtocol.CHANNEL_LOCAL, TabsProtocol.CHANNEL_DISCORD -> Category.LOCAL;
                case TabsProtocol.CHANNEL_PRIVATE -> Category.PRIVATE;
                case TabsProtocol.CHANNEL_STAFF, TabsProtocol.CHANNEL_ALERT -> Category.STAFF;
                case TabsProtocol.CHANNEL_TEAM -> Category.TEAM;
                default -> Category.SYSTEM;
            };
            if (category == Category.PRIVATE) {
                key = line.origin();
            }
        }
        // Comme un message systeme recu du serveur : les autres mods de chat (tetes, filtres...) le voient passer.
        // Auteur et serveur d'origine servent au survol (heure, serveur) et au menu du clic droit.
        TabState.receiveTagged(category, key, line.sender(), line.origin(),
                () -> Minecraft.getInstance().getChatListener().handleSystemMessage(
                        TabsProtocol.CHANNEL_LOCAL.equals(channel) && line.sender().isEmpty()
                                ? com.infinitecommunications.chat.client.AnnouncementPreview.delivered(line.message()) : line.message(), false));
    }

    // ---------------------------------------------------------------- vers le serveur

    /** A la connexion : signale au serveur que ce client a InfiniteCommunicationsChat (il repond par "hello"). */
    public static void sendReady() {
        send(new TabsProtocol.Ready(3));
    }

    /** Indique au serveur ou partent les messages du joueur : chat global ou ce serveur seulement. */
    public static void sendScope(boolean global) {
        send(new TabsProtocol.Scope(global));
    }

    /** Message pour l'onglet Staff ("staff") ou un canal ("#nom"). */
    public static void sendTo(String channel, String text) {
        send(new TabsProtocol.Send(channel, text.length() > 256 ? text.substring(0, 256) : text));
    }

    /** Demande la liste des canaux (ecran Canaux). */
    public static void requestChannels() {
        send(TabsProtocol.ChannelsRequest.INSTANCE);
    }

    /** Le serveur gere-t-il l'ecran Canaux ? (bridge assez recent, canaux actives) */
    public static boolean supportsChannelsScreen() {
        return connected();
    }

    /** Reagit a un message (ou retire sa reaction). */
    public static void sendReaction(String key, String emoji, boolean add) {
        send(new TabsProtocol.React(key, emoji, add));
    }

    public static boolean supportsPlayerHistory() {
        return false;
    }

    public static void requestPlayerHistory(String name) {
        send(new TabsProtocol.PlayerHistoryRequest(name));
    }

    public static boolean supportsReactions() {
        return connected();
    }

    /** Panel staff : demande son contenu (le serveur repond selon les permissions du joueur). */
    public static void requestPanel() {
        send(TabsProtocol.PanelRequest.INSTANCE);
    }

    /** Action du panel staff (voir {@link TabsProtocol.PanelAction}). */
    public static void panelAction(String kind, String... args) {
        send(new TabsProtocol.PanelAction(kind, List.of(args)));
    }

    public static boolean supportsPanel() {
        return connected();
    }

    /** Ecran facon Discord : une page de messages d'un salon. */
    public static void requestHistory(String channel, long beforeId, String query) {
        send(new TabsProtocol.HistoryRequest(channel, beforeId, query));
    }

    /** Ecran facon Discord : action sur un salon ou un message (voir {@link TabsProtocol.RoomAction}). */
    public static void roomAction(String kind, String channel, long id, String text) {
        send(new TabsProtocol.RoomAction(kind, channel, id, text));
    }

    public static void sendTyping(boolean typing) {
        send(new TabsProtocol.Typing(typing));
    }

    private static void send(TabsProtocol.Payload payload) {
        if (connected() && !(payload instanceof TabsProtocol.PlayerHistoryRequest)
                && !(payload instanceof TabsProtocol.HistoryRequest) && !(payload instanceof TabsProtocol.RoomAction)) {
            CHANNEL.sendToServer(payload);
        }
    }
}
