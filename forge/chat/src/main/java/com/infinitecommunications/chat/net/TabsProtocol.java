package com.infinitecommunications.chat.net;

import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Protocole partage avec le mod client Infinite Communications Chat (chat a onglets). Les deux mods declarent les memes
 * paquets ; ils sont optionnels : un client sans Infinite Communications Chat se connecte normalement et recoit le chat
 * habituel.
 *
 * <p>Toute modification doit etre reportee a l'identique dans Infinite Communications Chat (meme identifiants, meme
 * ordre des champs) et s'accompagner d'un changement de {@link #VERSION}.
 */
public final class TabsProtocol {

    public static final String NAMESPACE = "infinite_communications_chat";
    public static final String VERSION = "3";

    /** Canaux d'un message. Le client decide dans quels onglets il apparait. */
    public static final String CHANNEL_GLOBAL = "global";
    public static final String CHANNEL_LOCAL = "local";
    public static final String CHANNEL_DISCORD = "discord";
    /** {@code origin} : le correspondant (celui qui ecrit, ou celui a qui on ecrit). */
    public static final String CHANNEL_PRIVATE = "private";
    public static final String CHANNEL_STAFF = "staff";
    /** Alertes pour le staff (signalements, contournement de ban). */
    public static final String CHANNEL_ALERT = "alert";
    /** Chat d'equipe (FTB Teams). */
    public static final String CHANNEL_TEAM = "team";
    /** Prefixe des canaux thematiques : "#commerce". */
    public static final String CHANNEL_PREFIX = "#";

    public interface Payload {
        Type<? extends Payload> type();
    }

    public record Type<T extends Payload>(ResourceLocation id) {}

    private TabsProtocol() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(NAMESPACE, path);
    }

    private static final PacketCodec<List<String>> STRINGS =
            PacketCodec.STRING_UTF8.list(4096);

    /**
     * Client -> serveur, a la connexion : "j'ai Infinite Communications Chat". Seuls les joueurs qui l'ont envoye recoivent le
     * chat etiquete ; la simple presence des canaux ne suffit pas (un autre mod peut les declarer).
     */
    public record Ready(int protocol) implements TabsProtocol.Payload {
        public static final Type<Ready> TYPE = new Type<>(id("ready"));
        public static final PacketCodec<Ready> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.VAR_INT.encode(buf, value.protocol());
                },
                buf -> new Ready(PacketCodec.VAR_INT.decode(buf)));

        @Override
        public Type<Ready> type() {
            return TYPE;
        }
    }

    /** Serveur -> client, en reponse a {@link Ready} : le serveur gere les onglets. */
    public record Hello(String serverId, String serverName, boolean crossServer, boolean writesGlobal, int staffFlags,
                        boolean typing, boolean team) implements TabsProtocol.Payload {
        // Before Ready 3 the byte was a boolean and the panel followed staff chat.
        public static int flags(int protocol, boolean staff, boolean panel) {
            return (staff ? 1 : 0) | (protocol >= 3 ? 4 | (panel ? 2 : 0) : 0);
        }

        public boolean staff() { return (staffFlags & 1) != 0; }
        public boolean panel() { return (staffFlags & 4) == 0 ? staff() : (staffFlags & 2) != 0; }

        public static final Type<Hello> TYPE = new Type<>(id("hello"));
        // Ecrit a la main : StreamCodec.composite s'arrete a six champs.
        public static final PacketCodec<Hello> STREAM_CODEC = PacketCodec.of(
                (buf, hello) -> {
                    buf.writeUtf(hello.serverId());
                    buf.writeUtf(hello.serverName());
                    buf.writeBoolean(hello.crossServer());
                    buf.writeBoolean(hello.writesGlobal());
                    buf.writeByte(hello.staffFlags());
                    buf.writeBoolean(hello.typing());
                    buf.writeBoolean(hello.team());
                },
                buf -> new Hello(buf.readUtf(), buf.readUtf(), buf.readBoolean(), buf.readBoolean(), buf.readUnsignedByte(),
                        buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<Hello> type() {
            return TYPE;
        }
    }

    /** A server Infinite Communications en ligne ({@code address} vide : on ne peut pas le rejoindre depuis le chat). */
    public record ServerInfo(String id, String name, String address) {
        public static final PacketCodec<ServerInfo> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.id());
                    PacketCodec.STRING_UTF8.encode(buf, value.name());
                    PacketCodec.STRING_UTF8.encode(buf, value.address());
                },
                buf -> new ServerInfo(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf)));
    }

    /** Serveur -> client : les serveurs Infinite Communications en ligne (envoye a la connexion puis a chaque changement). */
    public record Servers(List<ServerInfo> servers) implements TabsProtocol.Payload {
        public static final Type<Servers> TYPE = new Type<>(id("servers"));
        public static final PacketCodec<Servers> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    ServerInfo.STREAM_CODEC.list(4096).encode(buf, value.servers());
                },
                buf -> new Servers(ServerInfo.STREAM_CODEC.list(4096).decode(buf)));

        @Override
        public Type<Servers> type() {
            return TYPE;
        }
    }

    /** Serveur -> client : les canaux thematiques rejoints par le joueur. */
    public record Channels(List<String> channels) implements TabsProtocol.Payload {
        public static final Type<Channels> TYPE = new Type<>(id("channels"));
        public static final PacketCodec<Channels> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    STRINGS.encode(buf, value.channels());
                },
                buf -> new Channels(STRINGS.decode(buf)));

        @Override
        public Type<Channels> type() {
            return TYPE;
        }
    }

    /**
     * Serveur -> client : une ligne de chat et son canal. {@code origin} : voir les canaux ; {@code sender} :
     * le joueur qui a ecrit (vide pour une annonce, une alerte ou un message venu de Discord).
     */
    public record Line(String channel, String origin, String sender, Component message) implements TabsProtocol.Payload {
        public static final Type<Line> TYPE = new Type<>(id("line"));
        public static final PacketCodec<Line> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.channel());
                    PacketCodec.STRING_UTF8.encode(buf, value.origin());
                    PacketCodec.STRING_UTF8.encode(buf, value.sender());
                    PacketCodec.COMPONENT.encode(buf, value.message());
                },
                buf -> new Line(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.COMPONENT.decode(buf)));

        @Override
        public Type<Line> type() {
            return TYPE;
        }
    }

    /** Client -> serveur : le joueur ecrit dans le chat global (true) ou seulement sur ce serveur (false). */
    public record Scope(boolean global) implements TabsProtocol.Payload {
        public static final Type<Scope> TYPE = new Type<>(id("scope"));
        public static final PacketCodec<Scope> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.BOOL.encode(buf, value.global());
                },
                buf -> new Scope(PacketCodec.BOOL.decode(buf)));

        @Override
        public Type<Scope> type() {
            return TYPE;
        }
    }

    /** Client -> serveur : message ecrit dans l'onglet Staff ("staff") ou dans un canal ("#nom"). */
    public record Send(String channel, String text) implements TabsProtocol.Payload {
        public static final Type<Send> TYPE = new Type<>(id("send"));
        public static final PacketCodec<Send> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.stringUtf8(32).encode(buf, value.channel());
                    PacketCodec.stringUtf8(256).encode(buf, value.text());
                },
                buf -> new Send(PacketCodec.stringUtf8(32).decode(buf),
                        PacketCodec.stringUtf8(256).decode(buf)));

        @Override
        public Type<Send> type() {
            return TYPE;
        }
    }

    /** Client -> serveur : le joueur ecrit (true, renvoye regulierement) ou a arrete (false). */
    public record Typing(boolean typing) implements TabsProtocol.Payload {
        public static final Type<Typing> TYPE = new Type<>(id("typing"));
        public static final PacketCodec<Typing> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.BOOL.encode(buf, value.typing());
                },
                buf -> new Typing(PacketCodec.BOOL.decode(buf)));

        @Override
        public Type<Typing> type() {
            return TYPE;
        }
    }

    /**
     * Serveur -> client : un autre joueur ecrit, ou a arrete. {@code remote} : il est sur un autre serveur et
     * ecrit dans le chat global.
     */
    public record TypingState(String name, boolean typing, boolean remote) implements TabsProtocol.Payload {
        public static final Type<TypingState> TYPE = new Type<>(id("typing_state"));
        public static final PacketCodec<TypingState> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.name());
                    PacketCodec.BOOL.encode(buf, value.typing());
                    PacketCodec.BOOL.encode(buf, value.remote());
                },
                buf -> new TypingState(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.BOOL.decode(buf),
                        PacketCodec.BOOL.decode(buf)));

        @Override
        public Type<TypingState> type() {
            return TYPE;
        }
    }

    /** Client -> serveur : demande la liste des canaux (ecran Canaux d'Infinite Communications Chat). */
    public record ChannelsRequest() implements TabsProtocol.Payload {
        public static final ChannelsRequest INSTANCE = new ChannelsRequest();
        public static final Type<ChannelsRequest> TYPE = new Type<>(id("channels_request"));
        public static final PacketCodec<ChannelsRequest> STREAM_CODEC = PacketCodec.unit(INSTANCE);

        @Override
        public Type<ChannelsRequest> type() {
            return TYPE;
        }
    }

    /** Un canal tel que le joueur le voit : prive ou non, et s'il en est membre. */
    public record ChannelEntry(String name, boolean isPrivate, boolean member) {
        public static final PacketCodec<ChannelEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.name());
                    PacketCodec.BOOL.encode(buf, value.isPrivate());
                    PacketCodec.BOOL.encode(buf, value.member());
                },
                buf -> new ChannelEntry(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.BOOL.decode(buf),
                        PacketCodec.BOOL.decode(buf)));
    }

    /**
     * Serveur -> client : les canaux visibles par le joueur (publics, et prives dont il est membre ; tous pour
     * le staff), et s'il peut les gerer (creer, ajouter des joueurs, supprimer).
     */
    public record ChannelDirectory(List<ChannelEntry> channels, boolean manager) implements TabsProtocol.Payload {
        public static final Type<ChannelDirectory> TYPE = new Type<>(id("channel_directory"));
        public static final PacketCodec<ChannelDirectory> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    ChannelEntry.STREAM_CODEC.list(4096).encode(buf, value.channels());
                    PacketCodec.BOOL.encode(buf, value.manager());
                },
                buf -> new ChannelDirectory(ChannelEntry.STREAM_CODEC.list(4096).decode(buf),
                        PacketCodec.BOOL.decode(buf)));

        @Override
        public Type<ChannelDirectory> type() {
            return TYPE;
        }
    }

    /** Serveur -> client : les joueurs connectes aux autres serveurs (completion des pseudos). */
    public record RemotePlayers(List<String> names) implements TabsProtocol.Payload {
        public static final Type<RemotePlayers> TYPE = new Type<>(id("remote_players"));
        public static final PacketCodec<RemotePlayers> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    STRINGS.encode(buf, value.names());
                },
                buf -> new RemotePlayers(STRINGS.decode(buf)));

        @Override
        public Type<RemotePlayers> type() {
            return TYPE;
        }
    }

    /**
     * Client -> serveur : reaction a un message ({@code key} : empreinte du message calculee par le client,
     * {@code emoji} : "like", "laugh", "love", "wow" ou "sad" ; {@code add} : ajout ou retrait).
     */
    public record React(String key, String emoji, boolean add) implements TabsProtocol.Payload {
        public static final Type<React> TYPE = new Type<>(id("react"));
        public static final PacketCodec<React> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.stringUtf8(64).encode(buf, value.key());
                    PacketCodec.stringUtf8(16).encode(buf, value.emoji());
                    PacketCodec.BOOL.encode(buf, value.add());
                },
                buf -> new React(PacketCodec.stringUtf8(64).decode(buf),
                        PacketCodec.stringUtf8(16).decode(buf),
                        PacketCodec.BOOL.decode(buf)));

        @Override
        public Type<React> type() {
            return TYPE;
        }
    }

    /** Serveur -> client : un joueur (de n'importe quel serveur) a reagi a un message, ou a retire sa reaction. */
    public record Reaction(String key, String emoji, String reactor, boolean add) implements TabsProtocol.Payload {
        public static final Type<Reaction> TYPE = new Type<>(id("reaction"));
        public static final PacketCodec<Reaction> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.key());
                    PacketCodec.STRING_UTF8.encode(buf, value.emoji());
                    PacketCodec.STRING_UTF8.encode(buf, value.reactor());
                    PacketCodec.BOOL.encode(buf, value.add());
                },
                buf -> new Reaction(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.BOOL.decode(buf)));

        @Override
        public Type<Reaction> type() {
            return TYPE;
        }
    }

    // ---------------------------------------------------------------- panel staff

    /** Client -> serveur : ouverture (ou relecture) du panel staff ; le serveur repond par {@link PanelData}. */
    public record PanelRequest() implements TabsProtocol.Payload {
        public static final PanelRequest INSTANCE = new PanelRequest();
        public static final Type<PanelRequest> TYPE = new Type<>(id("panel_request"));
        public static final PacketCodec<PanelRequest> STREAM_CODEC = PacketCodec.unit(INSTANCE);

        @Override
        public Type<PanelRequest> type() {
            return TYPE;
        }
    }

    /** Mode lent (secondes, 0 = non) et verrou d'un serveur, ou de tous ({@code scope} = "*"). */
    public record RuleEntry(String scope, int slowSeconds, boolean locked) {
        public static final PacketCodec<RuleEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.scope());
                    PacketCodec.VAR_INT.encode(buf, value.slowSeconds());
                    PacketCodec.BOOL.encode(buf, value.locked());
                },
                buf -> new RuleEntry(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.VAR_INT.decode(buf),
                        PacketCodec.BOOL.decode(buf)));
    }

    /** Annonce automatique ({@code servers} : "*" ou identifiants separes par des virgules). */
    public record AnnouncementEntry(long id, String message, int intervalMinutes, String servers, boolean discord,
                                    boolean enabled) {
        public static final PacketCodec<AnnouncementEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.VAR_LONG.encode(buf, value.id());
                    PacketCodec.STRING_UTF8.encode(buf, value.message());
                    PacketCodec.VAR_INT.encode(buf, value.intervalMinutes());
                    PacketCodec.STRING_UTF8.encode(buf, value.servers());
                    PacketCodec.BOOL.encode(buf, value.discord());
                    PacketCodec.BOOL.encode(buf, value.enabled());
                },
                buf -> new AnnouncementEntry(PacketCodec.VAR_LONG.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.VAR_INT.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.BOOL.decode(buf),
                        PacketCodec.BOOL.decode(buf)));
    }

    /** Mot filtre : masque (etoiles) ou message bloque. */
    public record FilterEntry(String word, boolean block) {
        public static final PacketCodec<FilterEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.word());
                    PacketCodec.BOOL.encode(buf, value.block());
                },
                buf -> new FilterEntry(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.BOOL.decode(buf)));
    }

    /** Message epingle d'une portee ("*" ou identifiant de serveur). */
    public record PinEntry(String scope, String message) {
        public static final PacketCodec<PinEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.scope());
                    PacketCodec.STRING_UTF8.encode(buf, value.message());
                },
                buf -> new PinEntry(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf)));
    }

    /** Signalement en attente ({@code count} : nombre de signalements regroupes). */
    public record ReportEntry(long id, String target, String reporter, String reason, String serverId, long createdAt,
                              int count) {
        // Ecrit a la main : StreamCodec.composite s'arrete a six champs.
        public static final PacketCodec<ReportEntry> STREAM_CODEC = PacketCodec.of(
                (buf, r) -> {
                    buf.writeVarLong(r.id());
                    buf.writeUtf(r.target());
                    buf.writeUtf(r.reporter());
                    buf.writeUtf(r.reason());
                    buf.writeUtf(r.serverId());
                    buf.writeVarLong(r.createdAt());
                    buf.writeVarInt(r.count());
                },
                buf -> new ReportEntry(buf.readVarLong(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                        buf.readVarLong(), buf.readVarInt()));
    }

    /**
     * Serveur -> client : contenu du panel staff. {@code access} : sections permises au joueur ({@link #PANEL_RULES},
     * {@link #PANEL_ANNOUNCEMENTS}, {@link #PANEL_FILTERS}, {@link #PANEL_PINS}, {@link #PANEL_REPORTS}).
     */
    public record PanelData(int access, List<ServerInfo> servers, List<RuleEntry> rules,
                            List<AnnouncementEntry> announcements, List<FilterEntry> filters, List<PinEntry> pins,
                            List<ReportEntry> reports) implements TabsProtocol.Payload {
        public static final Type<PanelData> TYPE = new Type<>(id("panel_data"));
        // Ecrit a la main : StreamCodec.composite s'arrete a six champs.
        public static final PacketCodec<PanelData> STREAM_CODEC = PacketCodec.of(
                (buf, d) -> {
                    buf.writeVarInt(d.access());
                    ServerInfo.STREAM_CODEC.list(4096).encode(buf, d.servers());
                    RuleEntry.STREAM_CODEC.list(4096).encode(buf, d.rules());
                    AnnouncementEntry.STREAM_CODEC.list(4096).encode(buf, d.announcements());
                    FilterEntry.STREAM_CODEC.list(4096).encode(buf, d.filters());
                    PinEntry.STREAM_CODEC.list(4096).encode(buf, d.pins());
                    ReportEntry.STREAM_CODEC.list(4096).encode(buf, d.reports());
                },
                buf -> new PanelData(buf.readVarInt(),
                        ServerInfo.STREAM_CODEC.list(4096).decode(buf),
                        RuleEntry.STREAM_CODEC.list(4096).decode(buf),
                        AnnouncementEntry.STREAM_CODEC.list(4096).decode(buf),
                        FilterEntry.STREAM_CODEC.list(4096).decode(buf),
                        PinEntry.STREAM_CODEC.list(4096).decode(buf),
                        ReportEntry.STREAM_CODEC.list(4096).decode(buf)));

        @Override
        public Type<PanelData> type() {
            return TYPE;
        }
    }

    public static final int PANEL_BAN = 128;
    public static final int PANEL_WARN = 256;
    public static final int PANEL_DESK = 512;

    public record StaffDetails(int request, String player, String uuid, long mute, long ban,
                               List<String> lines) implements TabsProtocol.Payload {
        public static final Type<StaffDetails> TYPE = new Type<>(id("staff_details"));
        public static final PacketCodec<StaffDetails> STREAM_CODEC = PacketCodec.of(
                (buf, data) -> {
                    buf.writeVarInt(data.request());
                    buf.writeUtf(data.player());
                    buf.writeUtf(data.uuid());
                    buf.writeVarLong(data.mute());
                    buf.writeVarLong(data.ban());
                    buf.writeVarInt(data.lines().size());
                    for (String line : data.lines()) buf.writeUtf(line, 2048);
                }, buf -> {
                    int request = buf.readVarInt();
                    String name = buf.readUtf(16);
                    String uuid = buf.readUtf(36);
                    long mute = buf.readVarLong();
                    long ban = buf.readVarLong();
                    int count = buf.readVarInt();
                    if (count < 0 || count > 64) throw new IllegalArgumentException("Invalid staff details");
                    var lines = new java.util.ArrayList<String>();
                    for (int i = 0; i < count; i++) lines.add(buf.readUtf(2048));
                    return new StaffDetails(request, name, uuid, mute, ban, lines);
                });

        @Override
        public Type<StaffDetails> type() {
            return TYPE;
        }
    }


    public static final int PANEL_HISTORY = 32;
    public static final int PANEL_UNMUTE = 64;

    public record Punishment(long id, String name, String kind, String actor, String reason, String server,
                             long created, long expires, String state, String endedBy, long ended) {}

    public record Punishments(int request, boolean more, String notice, List<Punishment> entries) implements TabsProtocol.Payload {
        public static final Type<Punishments> TYPE = new Type<>(id("punishments"));
        public static final PacketCodec<Punishments> STREAM_CODEC = PacketCodec.of(
                (buf, page) -> {
                    buf.writeVarInt(page.request());
                    buf.writeBoolean(page.more());
                    buf.writeUtf(page.notice());
                    buf.writeVarInt(page.entries().size());
                    for (Punishment row : page.entries()) {
                        buf.writeVarLong(row.id());
                        buf.writeUtf(row.name());
                        buf.writeUtf(row.kind());
                        buf.writeUtf(row.actor());
                        buf.writeUtf(row.reason());
                        buf.writeUtf(row.server());
                        buf.writeVarLong(row.created());
                        buf.writeVarLong(row.expires());
                        buf.writeUtf(row.state());
                        buf.writeUtf(row.endedBy());
                        buf.writeVarLong(row.ended());
                    }
                }, buf -> {
                    int request = buf.readVarInt();
                    boolean more = buf.readBoolean();
                    String notice = buf.readUtf();
                    int size = buf.readVarInt();
                    if (size < 0 || size > 12) throw new IllegalArgumentException("Invalid punishment page");
                    var rows = new java.util.ArrayList<Punishment>(size);
                    for (int i = 0; i < size; i++) {
                        rows.add(new Punishment(buf.readVarLong(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                                buf.readUtf(), buf.readUtf(), buf.readVarLong(), buf.readVarLong(), buf.readUtf(),
                                buf.readUtf(), buf.readVarLong()));
                    }
                    return new Punishments(request, more, notice, rows);
                });

        @Override
        public Type<Punishments> type() {
            return TYPE;
        }
    }


    public static final int PANEL_RULES = 1;
    public static final int PANEL_ANNOUNCEMENTS = 2;
    public static final int PANEL_FILTERS = 4;
    public static final int PANEL_PINS = 8;
    public static final int PANEL_REPORTS = 16;

    /**
     * Client -> serveur : action du panel staff. {@code kind} et {@code args} :
     * "rule" [portee, secondes, verrou], "announce_add" [message, minutes, serveurs, discord],
     * "announce_toggle" [id, actif], "announce_delete" [id], "filter_set" [mot, bloquer], "filter_delete" [mot],
     * "pin_set" [portee, message], "pin_delete" [portee], "report" [id, "ignore" | "mute" | "ban"].
     */
    public record PanelAction(String kind, List<String> args) implements TabsProtocol.Payload {
        public static final Type<PanelAction> TYPE = new Type<>(id("panel_action"));
        public static final PacketCodec<PanelAction> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.stringUtf8(32).encode(buf, value.kind());
                    PacketCodec.stringUtf8(4096).list(8).encode(buf, value.args());
                },
                buf -> new PanelAction(PacketCodec.stringUtf8(32).decode(buf),
                        PacketCodec.stringUtf8(4096).list(8).decode(buf)));

        @Override
        public Type<PanelAction> type() {
            return TYPE;
        }
    }

    /** Serveur -> client : messages epingles en haut du chat (liste vide : aucun). */
    public record Pinned(List<Component> lines) implements TabsProtocol.Payload {
        public static final Type<Pinned> TYPE = new Type<>(id("pinned"));
        public static final PacketCodec<Pinned> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.COMPONENT.list(4).encode(buf, value.lines());
                },
                buf -> new Pinned(PacketCodec.COMPONENT.list(4).decode(buf)));

        @Override
        public Type<Pinned> type() {
            return TYPE;
        }
    }

    // ---------------------------------------------------------------- ecran facon Discord

    /** Une reaction a un message conserve, et les joueurs qui l'ont mise. */
    public record ReactionEntry(String emoji, List<String> names) {
        public static final PacketCodec<ReactionEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.emoji());
                    STRINGS.encode(buf, value.names());
                },
                buf -> new ReactionEntry(PacketCodec.STRING_UTF8.decode(buf),
                        STRINGS.decode(buf)));
    }

    /**
     * Message conserve en base. {@code channel} : "global", "local", "staff", "#canal", "discord:salon" ou "@correspondant"
     * (vu par celui qui le recoit). {@code origin} : identifiant du serveur d'origine. {@code lang} : langue detectee
     * ("fr", "en", ou vide) ; {@code translated} : le message dans l'autre langue (vide s'il n'y en a pas).
     */
    public record StoredMessage(long id, String channel, String sender, String prefix, String origin, boolean discord,
                                String raw, Component body, long replyId, String replySender, String replyText,
                                long createdAt, long editedAt, boolean deleted, List<ReactionEntry> reactions, String lang,
                                Component translated) {
        public static final PacketCodec<StoredMessage> STREAM_CODEC = PacketCodec.of(
                (buf, m) -> {
                    buf.writeVarLong(m.id());
                    buf.writeUtf(m.channel());
                    buf.writeUtf(m.sender());
                    buf.writeUtf(m.prefix());
                    buf.writeUtf(m.origin());
                    buf.writeBoolean(m.discord());
                    buf.writeUtf(m.raw());
                    PacketCodec.COMPONENT.encode(buf, m.body());
                    buf.writeVarLong(m.replyId());
                    buf.writeUtf(m.replySender());
                    buf.writeUtf(m.replyText());
                    buf.writeVarLong(m.createdAt());
                    buf.writeVarLong(m.editedAt());
                    buf.writeBoolean(m.deleted());
                    ReactionEntry.STREAM_CODEC.list(4096).encode(buf, m.reactions());
                    buf.writeUtf(m.lang());
                    PacketCodec.COMPONENT.encode(buf, m.translated());
                },
                buf -> new StoredMessage(buf.readVarLong(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                        buf.readBoolean(), buf.readUtf(), PacketCodec.COMPONENT.decode(buf),
                        buf.readVarLong(), buf.readUtf(), buf.readUtf(), buf.readVarLong(), buf.readVarLong(),
                        buf.readBoolean(), ReactionEntry.STREAM_CODEC.list(4096).decode(buf), buf.readUtf(),
                        PacketCodec.COMPONENT.decode(buf)));
    }

    /** Un salon du joueur : non-lus, et premier message non lu ({@code firstUnread} : 0 s'il n'y en a pas). */
    public record RoomEntry(String channel, String label, boolean readOnly, int unread, long firstUnread) {
        public static final PacketCodec<RoomEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.channel());
                    PacketCodec.STRING_UTF8.encode(buf, value.label());
                    PacketCodec.BOOL.encode(buf, value.readOnly());
                    PacketCodec.VAR_INT.encode(buf, value.unread());
                    PacketCodec.VAR_LONG.encode(buf, value.firstUnread());
                },
                buf -> new RoomEntry(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.BOOL.decode(buf),
                        PacketCodec.VAR_INT.decode(buf),
                        PacketCodec.VAR_LONG.decode(buf)));
    }

    /** Serveur -> client : les salons conserves du joueur (a la connexion et quand ils changent). */
    public record Rooms(List<RoomEntry> rooms) implements TabsProtocol.Payload {
        public static final Type<Rooms> TYPE = new Type<>(id("rooms"));
        public static final PacketCodec<Rooms> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    RoomEntry.STREAM_CODEC.list(4096).encode(buf, value.rooms());
                },
                buf -> new Rooms(RoomEntry.STREAM_CODEC.list(4096).decode(buf)));

        @Override
        public Type<Rooms> type() {
            return TYPE;
        }
    }

    /** Serveur -> client : un message nouveau, modifie ou supprime. */
    public record MessagePush(StoredMessage message) implements TabsProtocol.Payload {
        public static final Type<MessagePush> TYPE = new Type<>(id("message_push"));
        public static final PacketCodec<MessagePush> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    StoredMessage.STREAM_CODEC.encode(buf, value.message());
                },
                buf -> new MessagePush(StoredMessage.STREAM_CODEC.decode(buf)));

        @Override
        public Type<MessagePush> type() {
            return TYPE;
        }
    }

    /** Client -> serveur : messages d'un salon avant {@code beforeId} (0 : les plus recents), filtres par {@code query}. */
    public record HistoryRequest(String channel, long beforeId, String query) implements TabsProtocol.Payload {
        public static final Type<HistoryRequest> TYPE = new Type<>(id("history_request"));
        public static final PacketCodec<HistoryRequest> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.stringUtf8(64).encode(buf, value.channel());
                    PacketCodec.VAR_LONG.encode(buf, value.beforeId());
                    PacketCodec.stringUtf8(64).encode(buf, value.query());
                },
                buf -> new HistoryRequest(PacketCodec.stringUtf8(64).decode(buf),
                        PacketCodec.VAR_LONG.decode(buf),
                        PacketCodec.stringUtf8(64).decode(buf)));

        @Override
        public Type<HistoryRequest> type() {
            return TYPE;
        }
    }

    /** Serveur -> client : une page de messages, du plus ancien au plus recent ; {@code more} : il en reste avant. */
    public record HistoryPage(String channel, long beforeId, String query, List<StoredMessage> messages, boolean more)
            implements TabsProtocol.Payload {
        public static final Type<HistoryPage> TYPE = new Type<>(id("history_page"));
        public static final PacketCodec<HistoryPage> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.channel());
                    PacketCodec.VAR_LONG.encode(buf, value.beforeId());
                    PacketCodec.STRING_UTF8.encode(buf, value.query());
                    StoredMessage.STREAM_CODEC.list(4096).encode(buf, value.messages());
                    PacketCodec.BOOL.encode(buf, value.more());
                },
                buf -> new HistoryPage(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.VAR_LONG.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        StoredMessage.STREAM_CODEC.list(4096).decode(buf),
                        PacketCodec.BOOL.decode(buf)));

        @Override
        public Type<HistoryPage> type() {
            return TYPE;
        }
    }

    /**
     * Client -> serveur : action sur un salon ou un message. {@code kind} : "reply" (le prochain message du joueur
     * repond a {@code id}), "edit" ({@code text} : le nouveau texte), "delete", "react" et "unreact" ({@code text} : la
     * reaction), "read" (lu jusqu'a {@code id} dans {@code channel}), "close" (ferme la conversation {@code channel}).
     */
    public record RoomAction(String kind, String channel, long id, String text) implements TabsProtocol.Payload {
        public static final Type<RoomAction> TYPE = new Type<>(TabsProtocol.id("room_action"));
        public static final PacketCodec<RoomAction> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.stringUtf8(16).encode(buf, value.kind());
                    PacketCodec.stringUtf8(64).encode(buf, value.channel());
                    PacketCodec.VAR_LONG.encode(buf, value.id());
                    PacketCodec.stringUtf8(512).encode(buf, value.text());
                },
                buf -> new RoomAction(PacketCodec.stringUtf8(16).decode(buf),
                        PacketCodec.stringUtf8(64).decode(buf),
                        PacketCodec.VAR_LONG.decode(buf),
                        PacketCodec.stringUtf8(512).decode(buf)));

        @Override
        public Type<RoomAction> type() {
            return TYPE;
        }
    }

    /** Les joueurs connectes a un serveur. */
    public record ServerPlayers(String id, String name, List<String> names) {
        public static final PacketCodec<ServerPlayers> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.id());
                    PacketCodec.STRING_UTF8.encode(buf, value.name());
                    STRINGS.encode(buf, value.names());
                },
                buf -> new ServerPlayers(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        STRINGS.decode(buf)));
    }

    /** Serveur -> client : qui est connecte, serveur par serveur (envoye quand ca change). */
    public record Presence(List<ServerPlayers> servers) implements TabsProtocol.Payload {
        public static final Type<Presence> TYPE = new Type<>(id("presence"));
        public static final PacketCodec<Presence> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    ServerPlayers.STREAM_CODEC.list(4096).encode(buf, value.servers());
                },
                buf -> new Presence(ServerPlayers.STREAM_CODEC.list(4096).decode(buf)));

        @Override
        public Type<Presence> type() {
            return TYPE;
        }
    }

    /** Un salon vocal : prive ou non, et les joueurs qui s'y trouvent ({@code memberIds} : leurs UUID, dans le meme ordre). */
    /** Une sanction de l'historique d'un joueur : BAN, MUTE ou WARN ; {@code expiresAt} vaut 0 si elle est definitive. */
    public record HistoryEntry(String type, String reason, String actor, long createdAt, long expiresAt, boolean inEffect) {
        public static final PacketCodec<HistoryEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.type());
                    PacketCodec.STRING_UTF8.encode(buf, value.reason());
                    PacketCodec.STRING_UTF8.encode(buf, value.actor());
                    PacketCodec.VAR_LONG.encode(buf, value.createdAt());
                    PacketCodec.VAR_LONG.encode(buf, value.expiresAt());
                    PacketCodec.BOOL.encode(buf, value.inEffect());
                },
                buf -> new HistoryEntry(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.VAR_LONG.decode(buf),
                        PacketCodec.VAR_LONG.decode(buf),
                        PacketCodec.BOOL.decode(buf)));
    }

    /** Client -> serveur : l'historique de ce joueur (reserve au staff). */
    public record PlayerHistoryRequest(String name) implements TabsProtocol.Payload {
        public static final Type<PlayerHistoryRequest> TYPE = new Type<>(id("player_history_request"));
        public static final PacketCodec<PlayerHistoryRequest> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.stringUtf8(16).encode(buf, value.name());
                },
                buf -> new PlayerHistoryRequest(PacketCodec.stringUtf8(16).decode(buf)));

        @Override
        public Type<PlayerHistoryRequest> type() {
            return TYPE;
        }
    }

    /** Serveur -> client : les sanctions du joueur, les plus recentes d'abord ({@code found} faux s'il est inconnu). */
    public record PlayerHistory(String name, boolean found, List<HistoryEntry> entries) implements TabsProtocol.Payload {
        public static final Type<PlayerHistory> TYPE = new Type<>(id("player_history"));
        public static final PacketCodec<PlayerHistory> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.name());
                    PacketCodec.BOOL.encode(buf, value.found());
                    HistoryEntry.STREAM_CODEC.list(4096).encode(buf, value.entries());
                },
                buf -> new PlayerHistory(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.BOOL.decode(buf),
                        HistoryEntry.STREAM_CODEC.list(4096).decode(buf)));

        @Override
        public Type<PlayerHistory> type() {
            return TYPE;
        }
    }

    /** Etat des services : 0 sans le service sur ce serveur, 1 en marche, 2 injoignable. */
    public record ServiceStatus(int translator, int relay) implements TabsProtocol.Payload {
        public static final Type<ServiceStatus> TYPE = new Type<>(id("service_status"));
        public static final PacketCodec<ServiceStatus> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.VAR_INT.encode(buf, value.translator());
                    PacketCodec.VAR_INT.encode(buf, value.relay());
                },
                buf -> new ServiceStatus(PacketCodec.VAR_INT.decode(buf),
                        PacketCodec.VAR_INT.decode(buf)));

        @Override
        public Type<ServiceStatus> type() {
            return TYPE;
        }
    }

    public record VoiceRoomEntry(String name, boolean isPrivate, List<String> members, List<String> memberIds, boolean temporary) {
        public static final PacketCodec<VoiceRoomEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.name());
                    PacketCodec.BOOL.encode(buf, value.isPrivate());
                    STRINGS.encode(buf, value.members());
                    STRINGS.encode(buf, value.memberIds());
                    PacketCodec.BOOL.encode(buf, value.temporary());
                },
                buf -> new VoiceRoomEntry(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.BOOL.decode(buf),
                        STRINGS.decode(buf),
                        STRINGS.decode(buf),
                        PacketCodec.BOOL.decode(buf)));
    }

    /** Un joueur connecte : son prefixe de grade, le poids de ce grade (pour l'ordre) et s'il est absent. */
    public record RosterEntry(String name, String prefix, int weight, boolean afk) {
        public static final PacketCodec<RosterEntry> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.STRING_UTF8.encode(buf, value.name());
                    PacketCodec.STRING_UTF8.encode(buf, value.prefix());
                    PacketCodec.VAR_INT.encode(buf, value.weight());
                    PacketCodec.BOOL.encode(buf, value.afk());
                },
                buf -> new RosterEntry(PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        PacketCodec.VAR_INT.decode(buf),
                        PacketCodec.BOOL.decode(buf)));
    }

    /** Serveur -> client : les joueurs connectes sur tous les serveurs, avec leur grade. */
    public record Roster(List<RosterEntry> players) implements TabsProtocol.Payload {
        public static final Type<Roster> TYPE = new Type<>(id("roster"));
        public static final PacketCodec<Roster> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    RosterEntry.STREAM_CODEC.list(4096).encode(buf, value.players());
                },
                buf -> new Roster(RosterEntry.STREAM_CODEC.list(4096).decode(buf)));

        @Override
        public Type<Roster> type() {
            return TYPE;
        }
    }

    /**
     * Serveur -> client : les salons vocaux que le joueur peut voir, et celui ou il est. {@code crossServer} : on y entend aussi
     * les joueurs des autres serveurs. Jamais envoye sans le mod de vocal.
     */
    public record VoiceState(boolean manager, boolean crossServer, String current, List<VoiceRoomEntry> rooms) implements TabsProtocol.Payload {
        public static final Type<VoiceState> TYPE = new Type<>(TabsProtocol.id("voice_state"));
        public static final PacketCodec<VoiceState> STREAM_CODEC = PacketCodec.of(
                (buf, value) -> {
                    PacketCodec.BOOL.encode(buf, value.manager());
                    PacketCodec.BOOL.encode(buf, value.crossServer());
                    PacketCodec.STRING_UTF8.encode(buf, value.current());
                    VoiceRoomEntry.STREAM_CODEC.list(4096).encode(buf, value.rooms());
                },
                buf -> new VoiceState(PacketCodec.BOOL.decode(buf),
                        PacketCodec.BOOL.decode(buf),
                        PacketCodec.STRING_UTF8.decode(buf),
                        VoiceRoomEntry.STREAM_CODEC.list(4096).decode(buf)));

        @Override
        public Type<VoiceState> type() {
            return TYPE;
        }
    }
}
