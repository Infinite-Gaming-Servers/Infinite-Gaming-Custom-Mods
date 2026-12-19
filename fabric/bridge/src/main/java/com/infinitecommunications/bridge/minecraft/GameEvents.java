package com.infinitecommunications.bridge.minecraft;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.infinitecommunications.bridge.Bridge;
import com.mojang.brigadier.ParseResults;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import com.infinitecommunications.bridge.compat.LuckPermsHook;
import com.infinitecommunications.bridge.config.BridgeConfig;
import com.infinitecommunications.bridge.discord.ChatWebhook;
import com.infinitecommunications.bridge.discord.DiscordLogs;
import com.infinitecommunications.bridge.i18n.Lang;
import com.infinitecommunications.bridge.permission.Permissions;
import com.infinitecommunications.bridge.sanction.SanctionService;
import com.infinitecommunications.bridge.chat.Ignores;
import com.infinitecommunications.bridge.chat.Replies;
import com.infinitecommunications.bridge.moderation.PrivateMessageLog;
import com.infinitecommunications.bridge.moderation.StaffPanel;
import com.infinitecommunications.bridge.moderation.TriggerWords;
import com.infinitecommunications.bridge.share.ShareCommands;
import com.infinitecommunications.bridge.share.Shares;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.infinitecommunications.bridge.util.Text;
import com.mojang.brigadier.context.ParsedCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Evenements du jeu (bus NeoForge). */
public final class GameEvents {

    /** Joueurs dont l'arrivee a ete annoncee sur Discord (pour annoncer leur depart de facon coherente). */
    private static final Set<UUID> ANNOUNCED = ConcurrentHashMap.newKeySet();
    private static int tickCounter;

    private GameEvents() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, selection) -> {
            BridgeCommands.register(dispatcher);
            ShareCommands.register(dispatcher);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onLogin(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> onLogout(handler.player));
        ServerLivingEntityEvents.AFTER_DEATH.register(GameEvents::onDeath);
        ServerTickEvents.END_SERVER_TICK.register(server -> onServerTick());
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, player, type) -> {
            String raw = message.signedContent();
            return !ChatGuard.shouldBlockPublic(player, raw)
                    && !TriggerWords.handle(player, "chat", player.getGameProfile().getName(), "", raw);
        });
        ServerMessageEvents.CHAT_MESSAGE.register((message, player, type) -> {
            Bridge bridge = Bridge.get();
            if (bridge != null) {
                relayChat(bridge, player, message.signedContent(), message.decoratedContent(), java.util.Optional.empty());
            }
        });
    }

    public static boolean beforeCommand(ParseResults<CommandSourceStack> parseResults) {
        CommandEvent event = new CommandEvent(parseResults);
        onPrivateMessageLog(event);
        if (!event.canceled) {
            onCommand(event);
        }
        if (!event.canceled) {
            onCrossServerMessage(event);
        }
        return event.canceled;
    }

    private static final class CommandEvent {
        private final ParseResults<CommandSourceStack> parseResults;
        private boolean canceled;

        private CommandEvent(ParseResults<CommandSourceStack> parseResults) {
            this.parseResults = parseResults;
        }

        ParseResults<CommandSourceStack> getParseResults() {
            return parseResults;
        }

        void setCanceled(boolean canceled) {
            this.canceled = canceled;
        }
    }

    // ---------------------------------------------------------------- connexion

    private static void onLogin(ServerPlayer player) {
        Bridge bridge = Bridge.get();
        if (bridge == null) {
            return;
        }
        // Filet de securite : normalement bloque avant l'entree en jeu (PlayerListMixin).
        var ban = bridge.cache().activeBan(player.getUUID());
        if (ban.isPresent()) {
            player.connection.disconnect(SanctionService.banScreen(ban.get()));
            return;
        }
        if (bridge.repository() != null) {
            bridge.repository().upsertPlayer(player.getUUID(), player.getGameProfile().getName(), Bridge.serverId());
            com.infinitecommunications.bridge.chat.Nicknames.load(bridge, player);
        }
        bridge.cache().activeMute(player.getUUID())
                .ifPresent(mute -> player.sendSystemMessage(SanctionService.muteMessage(mute)));

        boolean mustVerify = BridgeConfig.VERIFICATION_ENABLED.get() && !bridge.cache().isLinked(player.getUUID());
        // En mode "kick", un joueur non verifie repart aussitot : inutile d'annoncer son arrivee.
        if (BridgeConfig.STATUS_JOIN_LEAVE.get() && !(mustVerify && BridgeConfig.isKickMode())) {
            ANNOUNCED.add(player.getUUID());
            announce(bridge, player, "discord.status.join", "name", player.getGameProfile().getName(),
                    DiscordLogs.Kind.JOIN);
        }
        bridge.verification().onJoin(player);
        bridge.crossChat().onJoin(player);
        bridge.channels().onJoin(player);
        Ignores.onJoin(player);
        // Un peu apres l'arrivee : le client a eu le temps de s'annoncer (onglets d'Infinite Communications Chat).
        bridge.runOnMainLater(() -> {
            bridge.channels().deliverMail(player);
            // Sans Infinite Communications Chat, les messages epingles arrivent dans le chat (avec, en bandeau des la connexion).
            if (!ChatTabs.supports(player) && !player.hasDisconnected()) {
                bridge.moderation().sendPins(player);
            }
        }, 3000);
        bridge.ipGuard().onJoin(player);
    }

    private static void onLogout(ServerPlayer player) {
        Bridge bridge = Bridge.get();
        if (bridge == null) {
            return;
        }
        bridge.verification().onLeave(player);
        bridge.crossChat().onLeave(player);
        bridge.channels().onLeave(player);
        bridge.moderation().onLeave(player);
        Ignores.onLeave(player);
        Replies.onLeave(player);
        StaffPanel.onLeave(player);
        ChatTabs.onLogout(player);
        if (ANNOUNCED.remove(player.getUUID()) && BridgeConfig.STATUS_JOIN_LEAVE.get() && !bridge.isStopping()) {
            announce(bridge, player, "discord.status.leave", "name", player.getGameProfile().getName(),
                    DiscordLogs.Kind.LEAVE);
        }
    }

    // ---------------------------------------------------------------- chat

    public static void relayChat(Bridge bridge, ServerPlayer player, String rawText, Component chatMessage,
                                 java.util.Optional<Component> formatted) {
        var moderation = bridge.moderation();
        moderation.onPublicChat(player, rawText);
        String raw = moderation.clean(player, rawText);
        var rank = LuckPermsHook.rank(player.getUUID());
        if (formatted.isEmpty() && BridgeConfig.CHAT_CROSS_SERVER.get()) {
            Component body = moderation.clean(player, Shares.apply(chatMessage, player));
            formatted = java.util.Optional.of(LuckPermsHook.publicChat(player, body));
        }

        boolean showRank = BridgeConfig.CHAT_LUCKPERMS_PREFIX.get();
        String rawPrefix = showRank ? rank.plainPrefix() : "";
        String rawSuffix = showRank ? rank.plainSuffix() : "";
        bridge.crossChat().publish(player, rawPrefix, raw, formatted);
        if (!BridgeConfig.CHAT_TO_DISCORD.get() || !bridge.discord().isReady()) {
            return;
        }

        String prefix = Text.forDiscord(rawPrefix);
        String suffix = Text.forDiscord(rawSuffix);
        String nickname = com.infinitecommunications.bridge.chat.Nicknames.display(player);
        String name = Text.forDiscord(nickname);
        String message = Text.forDiscord(Shares.forDiscord(raw, player));
        if (ChatWebhook.isConfigured()) {
            // Avec un webhook, le pseudo et la tete du joueur portent l'information : pas de mise en forme.
            String display = (rawPrefix.isEmpty() ? "" : rawPrefix + " ") + nickname
                    + (rawSuffix.isEmpty() ? "" : " " + rawSuffix);
            if (ChatWebhook.send(player.getUUID(), player.getGameProfile().getName(), display, message)) {
                return;
            }
        }
        String serverName = BridgeConfig.SERVER_NAME.get();
        String line = Text.fill(BridgeConfig.CHAT_DISCORD_FORMAT.get(),
                "prefix", prefix.isBlank() ? "" : prefix.trim() + " ",
                "name", name,
                "suffix", suffix.isBlank() ? "" : " " + suffix,
                "server", serverName.isBlank() ? "" : Text.forDiscord(serverName),
                "message", message);
        bridge.discord().sendChat(line);
    }

    private static final Set<String> MSG_COMMANDS = Set.of("msg", "tell", "w");

    // ---------------------------------------------------------------- journal des messages prives

    private static final Set<String> PRIVATE_COMMANDS = Set.of("msg", "tell", "w", "teammsg", "tm");
    private static final Set<String> REPLY_COMMANDS = Set.of("r", "reply");
    /** Joueur qui vient de taper /r : le /msg qu'elle relance juste apres est note "(via /r)". */
    private static final java.util.Map<UUID, Long> REPLYING = new ConcurrentHashMap<>();
    private static int triggerReloadSeconds;

    /**
     * Chaque message prive, tel qu'il est tape, part dans logs/Infinite-Communications-BMP.log : avant tout traitement, donc meme s'il est
     * ensuite refuse (mute) ou relaye vers un autre serveur. S'il contient un mot surveille, une ligne part aussi dans
     * logs/Infinite-Communications-Triggers.log.
     */
    private static void onPrivateMessageLog(CommandEvent event) {
        CommandSourceStack source = event.getParseResults().getContext().getSource();
        String input = event.getParseResults().getReader().getString().trim();
        if (input.startsWith("/")) {
            input = input.substring(1);
        }
        String[] parts = input.split(" ", 2);
        String command = parts[0].toLowerCase(Locale.ROOT);
        if (command.startsWith("minecraft:")) {
            command = command.substring("minecraft:".length());
        }
        ServerPlayer player = source.getPlayer();
        if (REPLY_COMMANDS.contains(command)) {
            if (player != null) {
                REPLYING.put(player.getUUID(), System.currentTimeMillis());
            }
            return;
        }
        if (!PRIVATE_COMMANDS.contains(command) || parts.length < 2 || parts[1].isBlank()) {
            return;
        }
        String sender = player != null ? player.getGameProfile().getName() : source.getTextName();
        String target = "";
        String text = parts[1];
        if (!command.equals("teammsg") && !command.equals("tm")) {
            String[] rest = parts[1].split(" ", 2);
            if (rest.length < 2 || rest[1].isBlank()) {
                return;
            }
            target = rest[0];
            text = rest[1];
        }
        Long replied = player == null ? null : REPLYING.remove(player.getUUID());
        String note = replied != null && System.currentTimeMillis() - replied < 2000 ? "(via /r)" : "";
        boolean blocked = TriggerWords.handle(player, target.isEmpty() ? "team" : "dm", sender, target, text);
        PrivateMessageLog.message(sender, target, text, (note + (blocked ? " (blocked)" : "")).trim());
        if (blocked) {
            event.setCanceled(true);
        }
    }

    private static final Set<String> WORD_CHECKED_COMMANDS = Set.of("msg", "tell", "w", "me", "teammsg", "tm");

    /**
     * /msg a un joueur qui n'est pas sur ce serveur mais connecte a un autre serveur Infinite Communications : le message lui
     * est transmis par la base (Minecraft repondrait "aucun joueur trouve"). Apres le controle des mutes.
     */
    private static void onCrossServerMessage(CommandEvent event) {
        Bridge bridge = Bridge.get();
        ServerPlayer player = event.getParseResults().getContext().getSource().getPlayer();
        if (bridge == null || player == null || bridge.repository() == null) {
            return;
        }
        String input = event.getParseResults().getReader().getString().trim();
        if (input.startsWith("/")) {
            input = input.substring(1);
        }
        String[] parts = input.split(" ", 3);
        if (parts.length < 3 || !MSG_COMMANDS.contains(parts[0].toLowerCase(Locale.ROOT))
                || parts[1].startsWith("@") || parts[2].isBlank()) {
            return;
        }
        if (bridge.server().getPlayerList().getPlayerByName(parts[1]) != null) {
            return; // joueur sur ce serveur : /msg normal
        }
        String target = bridge.channels().remotePlayer(parts[1]);
        if (target != null) {
            event.setCanceled(true);
            bridge.channels().sendPrivate(player, target, parts[2]);
            return;
        }
        // Connecte nulle part : on garde le message, s'il s'agit bien d'un joueur deja venu sur le reseau.
        if (!BridgeConfig.CHAT_OFFLINE_MESSAGES.get() || !parts[1].matches("[A-Za-z0-9_]{3,16}")) {
            return;
        }
        event.setCanceled(true);
        String name = parts[1];
        String text = parts[2];
        bridge.resolvePlayer(name).thenAccept(ref -> bridge.runOnMain(() -> {
            if (ref == null) {
                player.sendSystemMessage(Lang.mc("cmd.player_unknown", "name", name));
            } else {
                bridge.channels().sendOffline(player, ref, text);
            }
        }));
    }

    /** Commandes de message privees interdites aux joueurs mutes (/msg, /tell, /me...). */
    private static void onCommand(CommandEvent event) {
        Bridge bridge = Bridge.get();
        if (bridge == null) {
            return;
        }
        CommandSourceStack source = event.getParseResults().getContext().getSource();
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return;
        }
        List<ParsedCommandNode<CommandSourceStack>> nodes = event.getParseResults().getContext().getNodes();
        if (nodes.isEmpty()) {
            return;
        }
        String root = nodes.get(0).getNode().getName().toLowerCase(Locale.ROOT);
        // Messages prives et /me : les mots bloques du panel staff s'y appliquent aussi.
        if (WORD_CHECKED_COMMANDS.contains(root)) {
            Component refused = bridge.moderation().checkWords(player, event.getParseResults().getReader().getString());
            if (refused != null) {
                event.setCanceled(true);
                player.sendSystemMessage(refused);
                return;
            }
        }
        var mute = bridge.cache().activeMute(player.getUUID());
        if (mute.isEmpty()) {
            return;
        }
        if (BridgeConfig.SANCTIONS_MUTE_BLOCKED_COMMANDS.get().contains(root)) {
            event.setCanceled(true);
            player.sendSystemMessage(SanctionService.muteMessage(mute.get()));
        }
    }

    // ---------------------------------------------------------------- divers

    private static void onDeath(LivingEntity entity, DamageSource source) {
        Bridge bridge = Bridge.get();
        if (bridge == null || !BridgeConfig.STATUS_DEATHS.get() || !(entity instanceof ServerPlayer player)) {
            return;
        }
        String message = source.getLocalizedDeathMessage(player).getString();
        announce(bridge, player, "discord.status.death", "message", message, DiscordLogs.Kind.DEATH);
    }

    /**
     * Annonce liee a un joueur : encart avec sa tete, ou simple ligne si les encarts sont desactives.
     *
     * <p>Seule la variable est nettoyee, jamais le modele : celui-ci contient volontairement du markdown
     * (le pseudo en gras), qui serait affiche tel quel s'il etait echappe.
     */
    private static void announce(Bridge bridge, ServerPlayer player, String key, String variable, String value,
                                 DiscordLogs.Kind kind) {
        if (BridgeConfig.isRichPresentation()) {
            // Dans un encart, le markdown n'a pas cours : on affiche le texte brut.
            bridge.discord().sendChatEmbed(DiscordLogs.playerStatus(
                    Lang.get(key, variable, Text.stripFormatting(value)), player.getUUID(),
                    player.getGameProfile().getName(), kind));
        } else {
            bridge.discord().sendChat(Lang.get(key, variable, Text.forDiscord(value)));
        }
    }

    private static void onServerTick() {
        Bridge bridge = Bridge.get();
        if (bridge == null || ++tickCounter < 20) {
            return;
        }
        tickCounter = 0;
        bridge.verification().tick();
        bridge.moderation().tick();
        bridge.updateOnlineSnapshot();
        // Les mots surveilles sont communs a tous les serveurs : chacun relit la liste toutes les minutes.
        if (++triggerReloadSeconds >= 60) {
            triggerReloadSeconds = 0;
            TriggerWords.reload(bridge.database());
        }
    }
}
