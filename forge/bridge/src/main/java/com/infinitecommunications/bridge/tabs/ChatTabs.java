package com.infinitecommunications.bridge.tabs;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.infinitecommunications.bridge.Bridge;
import com.infinitecommunications.bridge.chat.ChatChannels;
import com.infinitecommunications.bridge.chat.CrossServerChat;
import com.infinitecommunications.bridge.chat.Ignores;
import com.infinitecommunications.bridge.compat.FtbTeamsCompat;
import com.infinitecommunications.bridge.moderation.StaffPanel;
import com.infinitecommunications.bridge.config.BridgeConfig;
import com.infinitecommunications.bridge.data.Models.ServerStatus;
import com.infinitecommunications.bridge.permission.Permissions;
import com.infinitecommunications.bridge.util.Text;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.function.BiConsumer;

/**
 * Cote serveur du chat a onglets : pour les joueurs equipes d'Infinite Communications Chat, chaque ligne de chat part avec
 * son canal (global, local, discord, prive, staff, canaux) au lieu d'un simple message systeme. Les autres
 * joueurs ne voient aucune difference.
 */
public final class ChatTabs {

    /** Joueurs connectes qui se sont annonces avec Infinite Communications Chat. */
    private static final Set<UUID> READY = ConcurrentHashMap.newKeySet();
    /** Dernier "est en train d'ecrire" relaye, par joueur : limite le debit. */
    private static final Map<UUID, Long> TYPING_SENT = new ConcurrentHashMap<>();
    private static final long TYPING_MIN_INTERVAL_MS = 1000;
    /** Ecran Canaux (requete en base) : une demande par seconde au plus par joueur. */
    private static final Map<UUID, Long> DB_REQUEST = new ConcurrentHashMap<>();
    private static final long DB_REQUEST_MIN_INTERVAL_MS = 1000;

    private static boolean throttled(ServerPlayer player) {
        long now = System.currentTimeMillis();
        Long last = DB_REQUEST.put(player.getUUID(), now);
        return last != null && now - last < DB_REQUEST_MIN_INTERVAL_MS;
    }

    /** Auteur du message d'equipe FTB Teams en cours de diffusion (thread principal), ou null. */
    private static String teamSender;

    public static boolean teamTabAvailable() {
        return BridgeConfig.CHAT_TEAM.get() && FtbTeamsCompat.isLoaded();
    }

    public static void beginTeamMessage(UUID from) {
        Bridge bridge = Bridge.get();
        ServerPlayer author = bridge == null ? null : bridge.server().getPlayerList().getPlayer(from);
        teamSender = author == null ? "" : author.getGameProfile().getName();
    }

    public static void endTeamMessage() {
        teamSender = null;
    }

    /**
     * Ligne systeme envoyee a un joueur : pendant un message d'equipe FTB Teams, elle part dans l'onglet Equipe.
     *
     * @return true si elle a ete envoyee ainsi (le message systeme habituel est alors inutile)
     */
    public static boolean tagTeamLine(ServerPlayer player, Component line) {
        return teamSender != null && teamTabAvailable()
                && send(player, TabsProtocol.CHANNEL_TEAM, Bridge.serverId(), teamSender, line);
    }

    /** Derniere liste de serveurs envoyee aux clients. */
    private static volatile List<TabsProtocol.ServerInfo> servers = List.of();

    /** Joueurs connectes aux autres serveurs (derniere synchronisation). */
    public static List<String> remotePlayerNames() {
        return remotePlayers;
    }

    /** Serveurs Infinite Communications en ligne (derniere synchronisation). */
    public static List<TabsProtocol.ServerInfo> servers() {
        return servers;
    }
    /** Joueurs connectes aux autres serveurs, envoyes aux clients pour la completion des pseudos. */
    private static volatile List<String> remotePlayers = List.of();

    private ChatTabs() {
    }

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(TabsProtocol.NAMESPACE, "tabs"), () -> TabsProtocol.VERSION,
            NetworkRegistry.acceptMissingOr(TabsProtocol.VERSION), NetworkRegistry.acceptMissingOr(TabsProtocol.VERSION));

    public static void register() {
        toClient(0, TabsProtocol.Hello.class, TabsProtocol.Hello.STREAM_CODEC);
        toClient(1, TabsProtocol.Servers.class, TabsProtocol.Servers.STREAM_CODEC);
        toClient(2, TabsProtocol.Channels.class, TabsProtocol.Channels.STREAM_CODEC);
        toClient(3, TabsProtocol.Line.class, TabsProtocol.Line.STREAM_CODEC);
        toClient(4, TabsProtocol.TypingState.class, TabsProtocol.TypingState.STREAM_CODEC);
        toServer(5, TabsProtocol.Ready.class, TabsProtocol.Ready.STREAM_CODEC, ChatTabs::onReady);
        toServer(6, TabsProtocol.Scope.class, TabsProtocol.Scope.STREAM_CODEC, ChatTabs::onScope);
        toServer(7, TabsProtocol.Send.class, TabsProtocol.Send.STREAM_CODEC, ChatTabs::onSend);
        toServer(8, TabsProtocol.Typing.class, TabsProtocol.Typing.STREAM_CODEC, ChatTabs::onTyping);
        toClient(9, TabsProtocol.Reaction.class, TabsProtocol.Reaction.STREAM_CODEC);
        toServer(10, TabsProtocol.React.class, TabsProtocol.React.STREAM_CODEC, ChatTabs::onReact);
        toClient(11, TabsProtocol.RemotePlayers.class, TabsProtocol.RemotePlayers.STREAM_CODEC);
        toClient(12, TabsProtocol.ChannelDirectory.class, TabsProtocol.ChannelDirectory.STREAM_CODEC);
        toServer(13, TabsProtocol.ChannelsRequest.class, TabsProtocol.ChannelsRequest.STREAM_CODEC, ChatTabs::onChannelsRequest);
        toServer(14, TabsProtocol.PanelRequest.class, TabsProtocol.PanelRequest.STREAM_CODEC, StaffPanel::onRequest);
        toServer(15, TabsProtocol.PanelAction.class, TabsProtocol.PanelAction.STREAM_CODEC, StaffPanel::onAction);
        toClient(16, TabsProtocol.PanelData.class, TabsProtocol.PanelData.STREAM_CODEC);
        toClient(18, TabsProtocol.Punishments.class, TabsProtocol.Punishments.STREAM_CODEC);
        toClient(19, TabsProtocol.StaffDetails.class, TabsProtocol.StaffDetails.STREAM_CODEC);
        toClient(17, TabsProtocol.Pinned.class, TabsProtocol.Pinned.STREAM_CODEC);
    }

    private static <T> void toClient(int id, Class<T> type, PacketCodec<T> codec) {
        CHANNEL.messageBuilder(type, id, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> codec.encode(buffer, message)).decoder(codec::decode)
                .consumerMainThread((message, context) -> {}).add();
    }

    private static <T> void toServer(int id, Class<T> type, PacketCodec<T> codec, BiConsumer<T, ServerPlayer> handler) {
        CHANNEL.messageBuilder(type, id, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> codec.encode(buffer, message)).decoder(codec::decode)
                .consumerMainThread((message, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player != null && (message instanceof TabsProtocol.Ready || supports(player))) {
                        handler.accept(message, player);
                    }
                }).add();
    }

    public static void sendPayload(ServerPlayer player, TabsProtocol.Payload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }

    /**
     * Le joueur a-t-il Infinite Communications Chat ? Il faut qu'il se soit annonce : les canaux seuls ne suffisent pas, un
     * autre mod present sur son client pourrait les declarer sans savoir afficher le chat etiquete.
     */
    public static boolean supports(ServerPlayer player) {
        return READY.contains(player.getUUID());
    }

    /**
     * Envoie une ligne de chat avec son canal si le joueur a Infinite Communications Chat.
     *
     * @return false si le joueur n'a pas le mod : l'appelant envoie alors le message habituel
     */
    public static boolean send(ServerPlayer player, String channel, String origin, String sender, Component message) {
        // Auteur ignore (/ignore) : la ligne n'est pas envoyee du tout, sauf dans le chat staff.
        if (Ignores.ignores(player, sender) && !TabsProtocol.CHANNEL_STAFF.equals(channel)
                && !TabsProtocol.CHANNEL_ALERT.equals(channel)) {
            return true;
        }
        if (!supports(player)) {
            return false;
        }
        sendPayload(player, new TabsProtocol.Line(channel, origin, sender == null ? "" : sender, message));
        return true;
    }

    /** Derniere ligne analysee par {@link #senderOf} : LPC envoie la meme ligne a chaque joueur, une a une. */
    private static Component lastLine;
    private static String lastSender = "";

    /**
     * Auteur d'une ligne de chat deja mise en forme (LPC ne le transmet pas) : le joueur connecte dont le pseudo
     * apparait avant le premier ":" (le plus long s'il y en a plusieurs), ou vide. Calcule une fois par ligne.
     */
    public static String senderOf(ServerPlayer anyPlayer, Component line) {
        return senderOf(anyPlayer.server, line);
    }

    public static String senderOf(net.minecraft.server.MinecraftServer server, Component line) {
        if (line == lastLine) {
            return lastSender;
        }
        String text = line.getString();
        int colon = text.indexOf(':');
        String head = colon < 0 ? text : text.substring(0, colon);
        String found = Text.knownNameIn(head, onlineNames(server));
        lastLine = line;
        lastSender = found;
        return found;
    }

    /** Pseudo reel derriere un nom d'affichage ("[Owner]  Dev" : grade pose par une equipe du tableau de scores). */
    public static String realName(net.minecraft.server.MinecraftServer server, String display) {
        var online = server.getPlayerList();
        if (online.getPlayerByName(display) != null) return online.getPlayerByName(display).getGameProfile().getName();
        String matched = null;
        for (ServerPlayer player : online.getPlayers()) {
            if (!player.getDisplayName().getString().equals(display)) continue;
            if (matched != null) return "";
            matched = player.getGameProfile().getName();
        }
        return matched == null ? Text.playerName(display, onlineNames(server)) : matched;
    }

    private static List<String> onlineNames(net.minecraft.server.MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().map(player -> player.getGameProfile().getName()).toList();
    }

    /** Envoie une ligne a un joueur : etiquetee s'il a Infinite Communications Chat, en message systeme sinon. */
    public static void deliver(ServerPlayer player, String channel, String origin, String sender, Component message) {
        if (!send(player, channel, origin, sender, message)) {
            player.sendSystemMessage(message);
        }
    }

    // ---------------------------------------------------------------- connexion

    /** Le client s'annonce : on lui decrit ce serveur, les serveurs en ligne et ses canaux. */
    private static void onReady(TabsProtocol.Ready payload, ServerPlayer player) {
        Bridge bridge = Bridge.get();
        if (bridge == null) {
            return;
        }
        READY.add(player.getUUID());
        String name = BridgeConfig.SERVER_NAME.get();
        boolean crossServer = CrossServerChat.isEnabled();
        sendPayload(player, new TabsProtocol.Hello(Bridge.serverId(),
                name.isBlank() ? Bridge.serverId() : name, crossServer,
                crossServer && bridge.crossChat().isGlobal(player.getUUID()),
                TabsProtocol.Hello.flags(payload.protocol(), bridge.channels().isStaff(player), StaffPanel.access(player) != 0),
                BridgeConfig.CHAT_TYPING.get(), teamTabAvailable()));
        sendPayload(player, new TabsProtocol.Servers(servers));
        sendPayload(player, new TabsProtocol.RemotePlayers(List.of()));
        sendChannels(player);
        sendPinned(player, bridge.moderation().pinnedLines());
    }

    public static void onLogout(ServerPlayer player) {
        READY.remove(player.getUUID());
        REACTED.remove(player.getUUID());
        DB_REQUEST.remove(player.getUUID());
        if (TYPING_SENT.remove(player.getUUID()) != null) {
            broadcastTyping(player, false);
            Bridge bridge = Bridge.get();
            if (bridge != null && CrossServerChat.isEnabled()) {
                bridge.channels().publishTyping(player.getGameProfile().getName(), false);
            }
        }
    }

    /** Messages epingles en haut du chat. */
    public static void sendPinned(ServerPlayer player, List<Component> lines) {
        if (supports(player)) {
            sendPayload(player, new TabsProtocol.Pinned(lines));
        }
    }

    /** Canaux thematiques du joueur (a la connexion et a chaque changement). */
    public static void sendChannels(ServerPlayer player) {
        Bridge bridge = Bridge.get();
        if (bridge != null && supports(player) && ChatChannels.channelsEnabled()) {
            sendPayload(player, new TabsProtocol.Channels(bridge.channels().channelsOf(player.getUUID())));
        }
    }

    /** Serveurs en ligne, mis a jour a chaque synchronisation ; envoyes aux clients seulement s'ils changent. */
    public static void updateServers(List<ServerStatus> online) {
        List<TabsProtocol.ServerInfo> list = online.stream()
                .map(st -> new TabsProtocol.ServerInfo(st.serverId(),
                        st.displayName() == null || st.displayName().isBlank() ? st.serverId() : st.displayName(),
                        st.address() == null ? "" : st.address()))
                .toList();
        if (list.equals(servers)) {
            return;
        }
        servers = list;
        Bridge bridge = Bridge.get();
        if (bridge == null) {
            return;
        }
        for (ServerPlayer player : bridge.server().getPlayerList().getPlayers()) {
            if (supports(player)) {
                sendPayload(player, new TabsProtocol.Servers(list));
            }
        }
    }

    /** Joueurs des autres serveurs, mis a jour a chaque synchronisation ; envoyes seulement s'ils changent. */
    public static void updateRemotePlayers(List<String> names) {
        remotePlayers = names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    // ---------------------------------------------------------------- messages du client

    /** Le joueur change d'onglet d'ecriture : global ou serveur seul. */
    private static void onScope(TabsProtocol.Scope payload, ServerPlayer player) {
        Bridge bridge = Bridge.get();
        if (bridge != null && CrossServerChat.isEnabled()
                && bridge.crossChat().isGlobal(player.getUUID()) != payload.global()) {
            bridge.crossChat().setGlobal(player.getUUID(), payload.global());
        }
    }

    /** Message ecrit dans l'onglet Staff ou dans un canal thematique. */
    private static void onSend(TabsProtocol.Send payload, ServerPlayer player) {
        Bridge bridge = Bridge.get();
        if (bridge == null) {
            return;
        }
        String text = Text.stripFormatting(payload.text()).trim();
        if (TabsProtocol.CHANNEL_STAFF.equals(payload.channel())) {
            bridge.channels().sendStaff(player, text);
        } else if (TabsProtocol.CHANNEL_TEAM.equals(payload.channel())) {
            bridge.channels().sendTeam(player, text);
        } else if (payload.channel().startsWith(com.infinitecommunications.bridge.chat.ChatChannels.SERVER_ROUTE)) {
            bridge.channels().sendToServer(player, payload.channel().substring(
                    com.infinitecommunications.bridge.chat.ChatChannels.SERVER_ROUTE.length()), text);
        } else if (payload.channel().startsWith(TabsProtocol.CHANNEL_PREFIX)) {
            bridge.channels().sendChannel(player, ChatChannels.normalize(payload.channel()), text);
        }
    }

    /**
     * Ecran Canaux d'Infinite Communications Chat : les canaux que le joueur peut voir (publics, prives dont il est membre ;
     * tous pour le staff), et s'il peut les gerer.
     */
    private static void onChannelsRequest(TabsProtocol.ChannelsRequest payload, ServerPlayer player) {
        Bridge bridge = Bridge.get();
        if (bridge == null || bridge.repository() == null || !ChatChannels.channelsEnabled()
                || throttled(player)) {
            return;
        }
        boolean manager = Permissions.has(player, Permissions.CHANNELS_MANAGE);
        List<String> mine = bridge.channels().channelsOf(player.getUUID());
        bridge.channels().list().thenAccept(infos -> {
            List<TabsProtocol.ChannelEntry> entries = infos.stream()
                    .filter(info -> !info.isPrivate() || manager || mine.contains(info.name()))
                    .map(info -> new TabsProtocol.ChannelEntry(info.name(), info.isPrivate(), mine.contains(info.name())))
                    .toList();
            bridge.runOnMain(() -> {
                if (!player.hasDisconnected()) {
                    sendPayload(player, new TabsProtocol.ChannelDirectory(entries, manager));
                }
            });
        });
    }

    /** Reactions possibles (le client choisit l'apparence : emoji Emojiful ou symbole). */
    private static final Set<String> EMOJIS = Set.of("like", "laugh", "love", "wow", "sad");
    private static final Map<UUID, Long> REACTED = new ConcurrentHashMap<>();
    private static final long REACT_MIN_INTERVAL_MS = 300;

    /** Un joueur reagit a un message : relaye a tous les joueurs equipes d'Infinite Communications Chat, sur tous les serveurs. */
    private static void onReact(TabsProtocol.React payload, ServerPlayer player) {
        Bridge bridge = Bridge.get();
        if (bridge == null || !EMOJIS.contains(payload.emoji())
                || payload.key().isBlank() || !payload.key().matches("[0-9a-f]{8,64}")) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = REACTED.put(player.getUUID(), now);
        if (last != null && now - last < REACT_MIN_INTERVAL_MS) {
            return;
        }
        String name = player.getGameProfile().getName();
        deliverReaction(payload.key(), payload.emoji(), name, payload.add());
        bridge.channels().publishReaction(payload.key(), payload.emoji(), name, payload.add());
    }

    /** Reaction (de ce serveur ou d'un autre) envoyee aux joueurs d'ici equipes d'Infinite Communications Chat. */
    public static void deliverReaction(String key, String emoji, String reactor, boolean add) {
        Bridge bridge = Bridge.get();
        if (bridge == null || !EMOJIS.contains(emoji)) {
            return;
        }
        var payload = new TabsProtocol.Reaction(key, emoji, reactor, add);
        for (ServerPlayer player : bridge.server().getPlayerList().getPlayers()) {
            if (supports(player)) {
                sendPayload(player, payload);
            }
        }
    }

    /** "Est en train d'ecrire" : relaye aux autres joueurs du serveur equipes d'Infinite Communications Chat. */
    private static void onTyping(TabsProtocol.Typing payload, ServerPlayer player) {
        if (!BridgeConfig.CHAT_TYPING.get()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (payload.typing()) {
            Long last = TYPING_SENT.get(player.getUUID());
            if (last != null && now - last < TYPING_MIN_INTERVAL_MS) {
                return;
            }
            TYPING_SENT.put(player.getUUID(), now);
        } else if (TYPING_SENT.remove(player.getUUID()) == null) {
            return;
        }
        broadcastTyping(player, payload.typing());
        // Dans le chat global, les autres serveurs le voient aussi ecrire.
        Bridge bridge = Bridge.get();
        if (bridge != null && CrossServerChat.isEnabled() && bridge.crossChat().isGlobal(player.getUUID())) {
            bridge.channels().publishTyping(player.getGameProfile().getName(), payload.typing());
        }
    }

    /** Un joueur d'un autre serveur ecrit dans le chat global. */
    public static void remoteTyping(String name, boolean typing) {
        Bridge bridge = Bridge.get();
        if (bridge == null) {
            return;
        }
        var state = new TabsProtocol.TypingState(name, typing, true);
        for (ServerPlayer player : bridge.server().getPlayerList().getPlayers()) {
            if (supports(player) && bridge.crossChat().isGlobal(player.getUUID()) && !Ignores.ignores(player, name)) {
                sendPayload(player, state);
            }
        }
    }

    private static void broadcastTyping(ServerPlayer player, boolean typing) {
        Bridge bridge = Bridge.get();
        if (bridge == null) {
            return;
        }
        var state = new TabsProtocol.TypingState(player.getGameProfile().getName(), typing, false);
        for (ServerPlayer other : bridge.server().getPlayerList().getPlayers()) {
            if (other != player && supports(other) && !Ignores.ignores(other, state.name())) {
                sendPayload(other, state);
            }
        }
    }
}
