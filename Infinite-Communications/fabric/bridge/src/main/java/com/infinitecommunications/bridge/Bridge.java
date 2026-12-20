package com.infinitecommunications.bridge;

import com.infinitecommunications.bridge.platform.Platform;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.infinitecommunications.bridge.chat.ChatChannels;
import com.infinitecommunications.bridge.chat.CrossServerChat;
import com.infinitecommunications.bridge.chat.PollService;
import com.infinitecommunications.bridge.moderation.ChatModeration;
import com.infinitecommunications.bridge.config.BridgeConfig;
import com.infinitecommunications.bridge.data.BridgeCache;
import com.infinitecommunications.bridge.data.Models.Link;
import com.infinitecommunications.bridge.data.Models.PlayerRef;
import com.infinitecommunications.bridge.data.Models.Sanction;
import com.infinitecommunications.bridge.data.Models.ServerStatus;
import com.infinitecommunications.bridge.data.Repository;
import com.infinitecommunications.bridge.db.Database;
import com.infinitecommunications.bridge.db.PrimaryElection;
import com.infinitecommunications.bridge.discord.DiscordBot;
import com.infinitecommunications.bridge.i18n.Lang;
import com.infinitecommunications.bridge.report.ReportService;
import com.infinitecommunications.bridge.security.IpGuard;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.infinitecommunications.bridge.sanction.SanctionService;
import com.infinitecommunications.bridge.verification.VerificationService;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

/**
 * Point central du mod : detient la base, le cache, le bot Discord et les services.
 * Cree au demarrage du serveur, detruit a son arret.
 */
public final class Bridge {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile Bridge instance;

    private final MinecraftServer server;
    private final BridgeCache cache = new BridgeCache();
    private final DiscordBot discord;
    private final VerificationService verification;
    private final SanctionService sanctions;
    private final ReportService reports;
    private final CrossServerChat crossChat;
    private final ChatChannels channels;
    private final PollService polls;
    private final ChatModeration moderation;
    private final IpGuard ipGuard;
    private final ScheduledExecutorService scheduler;

    /** Photo des joueurs connectes, prise sur le thread principal et lue par le thread de synchro. */
    private volatile List<String> onlineNames = List.of();
    private volatile Database database;
    private volatile PrimaryElection election;
    private volatile boolean primary;
    private volatile Repository repository;
    private volatile boolean stopping;
    private int maxPlayers;
    /** Compteur de cycles de synchronisation (thread de synchro uniquement). */
    private int syncCycles;
    private static final int COMMAND_CHECK_EVERY = 20;

    private Bridge(MinecraftServer server) {
        this.server = server;
        this.discord = new DiscordBot(this);
        this.verification = new VerificationService(this);
        this.sanctions = new SanctionService(this);
        this.reports = new ReportService(this);
        this.crossChat = new CrossServerChat(this);
        this.channels = new ChatChannels(this);
        this.polls = new PollService(this);
        this.moderation = new ChatModeration(this);
        this.ipGuard = new IpGuard(this);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Infinite Communications Bridge - Sync");
            t.setDaemon(true);
            return t;
        });
    }

    /** @return l'instance active, ou null si le serveur n'est pas demarre. */
    public static Bridge get() {
        return instance;
    }

    // ---------------------------------------------------------------- cycle de vie

    static synchronized boolean start(MinecraftServer server) {
        if (instance != null) {
            return false;
        }
        Bridge bridge = new Bridge(server);
        try {
            Lang.load(Platform.configDirectory(), BridgeConfig.LANGUAGE.get());
            bridge.maxPlayers = server.getMaxPlayers();
            bridge.updateOnlineSnapshot();
            instance = bridge;
            bridge.discord.start();
            int interval = BridgeConfig.SANCTIONS_POLL_SECONDS.get();
            bridge.scheduler.scheduleWithFixedDelay(bridge.sanctions::pollSignals, 200, 200, TimeUnit.MILLISECONDS);
            bridge.scheduler.scheduleWithFixedDelay(bridge::safeSync, 0, interval, TimeUnit.SECONDS);
            if (CrossServerChat.relayActive()) {
                int delay = BridgeConfig.CHAT_CROSS_SERVER_POLL.get();
                bridge.scheduler.scheduleWithFixedDelay(bridge::pollChat, delay, delay, TimeUnit.SECONDS);
            }
            return true;
        } catch (RuntimeException | Error failure) {
            instance = null;
            bridge.close();
            throw failure;
        }
    }

    private void pollChat() {
        if (!stopping) {
            try {
                crossChat.poll();
            } catch (RuntimeException failure) {
                LOGGER.warn("Chat synchronization failed", failure);
            }
        }
    }

    static synchronized void stop(MinecraftServer server) {
        Bridge bridge = instance;
        if (bridge != null && bridge.server == server) {
            instance = null;
            bridge.close();
        }
    }

    private void close() {
        stopping = true;
        scheduler.shutdownNow();
        // Wait for any active sync to finish publishing its resources.
        synchronized (this) {
            primary = false;
            try {
                if (election != null) {
                    election.close();
                }
            } finally {
                try {
                    discord.shutdown();
                } finally {
                    if (database != null) {
                        database.close();
                    }
                }
            }
        }
    }

    private void connectDatabase() {
        try {
            Database candidate = Database.connect(BridgeConfig.DB_HOST.get(), BridgeConfig.DB_PORT.get(), BridgeConfig.DB_NAME.get(),
                    BridgeConfig.DB_USER.get(), BridgeConfig.DB_PASSWORD.get(), BridgeConfig.DB_PARAMETERS.get(),
                    BridgeConfig.DB_TABLE_PREFIX.get(), BridgeConfig.DB_POOL_SIZE.get());
            try {
                Repository repo = new Repository(candidate);
                com.infinitecommunications.bridge.moderation.TriggerWords.reload(candidate);
                election = new PrimaryElection(candidate,
                        "infinite-communications:" + candidate.databaseName() + ":" + candidate.tablePrefix() + "primary");
                database = candidate;
                repository = repo;
            } finally {
                if (database != candidate) {
                    candidate.close();
                }
            }
            LOGGER.info("[Infinite Communications Bridge] Connected to MySQL.");
        } catch (Exception e) {
            LOGGER.error("[Infinite Communications Bridge] Database unavailable ({}). Verification and sanctions suspended."
                    + " Retrying next sync.", e.getMessage());
        }
    }

    /** Reprise des donnees de l'ancien mod (voir Repository#importLegacyPlayers). */
    private void importLegacyData() {
        if (!BridgeConfig.DB_IMPORT_LEGACY.get()) {
            return;
        }
        try {
            int rows = repository.importLegacyPlayers();
            if (rows >= 0) {
                LOGGER.info("[Infinite Communications Bridge] Legacy players imported ({} rows processed).", rows);
            }
        } catch (Exception e) {
            LOGGER.error("[Infinite Communications Bridge] Failed to import legacy players : {}", e.getMessage());
        }
    }

    private synchronized void safeSync() {
        if (stopping) {
            return;
        }
        try {
            if (BridgeConfig.STATUS_BOT_PRESENCE.get()
                    && "local".equals(BridgeConfig.STATUS_BOT_PRESENCE_SCOPE.get())) {
                discord.updatePresence(onlineNames.size());
            }
            if (database == null) {
                connectDatabase();
                if (database == null) {
                    return;
                }
                importLegacyData();
            }
            if (!stopping) {
                crossChat.start();
                syncNow();
            }
        } catch (Throwable t) {
            if (election != null) {
                election.close();
            }
            primary = false;
            if (!stopping) {
                LOGGER.error("[Infinite Communications Bridge] Database synchronization failed", t);
            }
        }
    }

    /**
     * Recharge liaisons et sanctions depuis la base partagee (changements faits sur les autres serveurs ou
     * sur Discord), puis applique les consequences en jeu. Le serveur primaire gere aussi les expirations.
     */
    private void syncNow() {
        sanctions.startSignals();

        long start = System.currentTimeMillis();
        Map<UUID, Link> links = repository.loadAllLinks().join();
        List<Sanction> active = repository.loadActive(start).join();
        if (stopping) {
            return;
        }
        updatePrimary();
        cache.replaceLinks(links, start);
        cache.replaceSanctions(active, start);
        runOnMain(this::enforceOnlinePlayers);

        // Chaque serveur signale son etat : c'est ce qui alimente /online et le statut du bot.
        repository.heartbeat(Bridge.serverId(), BridgeConfig.SERVER_NAME.get(), onlineNames,
                maxPlayers, BridgeConfig.PUBLIC_ADDRESS.get()).join();
        // Serveurs en ligne, pour les liens "rejoindre ce serveur" d'Infinite Communications Chat.
        long seen = System.currentTimeMillis();
        List<ServerStatus> online = repository.loadServers().join().stream().filter(st -> st.isOnline(seen)).toList();
        if (isPrimary() && BridgeConfig.STATUS_BOT_PRESENCE.get()
                && "network".equals(BridgeConfig.STATUS_BOT_PRESENCE_SCOPE.get())) {
            discord.updatePresence(online.stream().mapToInt(ServerStatus::players).sum());
        }
        channels.updateRemotePlayers(online);
        runOnMain(() -> ChatTabs.updateServers(online));
        polls.closeDue();
        moderation.reload();
        if (isPrimary() && discord.isReady()) {
            long now = System.currentTimeMillis();
            // Toutes les ~5 minutes : nos commandes Discord existent-elles toujours ?
            if (++syncCycles % COMMAND_CHECK_EVERY == 0) {
                discord.ensureCommands();
            }
            sanctions.handleExpired(repository.expireDue(now).join());
            sanctions.refreshDiscordTimeouts(now);
            repository.purgeExpiredCodes(now);
            // Le chat inter-serveurs n'est qu'un relais : on ne garde pas d'historique en base.
            repository.purgeChat(now - TimeUnit.MINUTES.toMillis(5),
                    now - TimeUnit.HOURS.toMillis(BridgeConfig.CHAT_CHANNEL_HISTORY_HOURS.get()));
            ipGuard.purge();
            repository.purgeMail(now - TimeUnit.DAYS.toMillis(BridgeConfig.CHAT_OFFLINE_DAYS.get()));
            repository.purgeShares(now - TimeUnit.MINUTES.toMillis(30));
        }
    }

    /** Determine si ce serveur est primaire, selon le mode configure. */
    private void updatePrimary() {
        boolean now = switch (BridgeConfig.DISCORD_PRIMARY_MODE.get()) {
            case "always" -> true;
            case "never" -> false;
            default -> election != null && election.tick();
        };
        if (now != primary) {
            primary = now;
            LOGGER.info(now ? "[Infinite Communications Bridge] This server became primary."
                    : "[Infinite Communications Bridge] This server lost primary status.");
            if (now) {
                discord.onBecamePrimary();
            }
        }
    }

    /** Appele chaque seconde sur le thread principal. */
    public void updateOnlineSnapshot() {
        if (stopping || server.getPlayerList() == null) {
            return;
        }
        onlineNames = server.getPlayerList().getPlayers().stream()
                .map(p -> p.getGameProfile().getName())
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public List<String> onlineNames() {
        return onlineNames;
    }

    /** Expulse les joueurs connectes qui viennent d'etre bannis (depuis un autre serveur ou Discord). */
    private void enforceOnlinePlayers() {
        var players = server.getPlayerList();
        if (stopping || players == null) {
            return;
        }
        for (ServerPlayer player : List.copyOf(players.getPlayers())) {
            cache.activeBan(player.getUUID()).ifPresent(ban -> player.connection.disconnect(SanctionService.banScreen(ban)));
        }
    }

    // ---------------------------------------------------------------- acces

    public MinecraftServer server() {
        return server;
    }

    public BridgeCache cache() {
        return cache;
    }

    public DiscordBot discord() {
        return discord;
    }

    public VerificationService verification() {
        return verification;
    }

    public SanctionService sanctions() {
        return sanctions;
    }

    public ReportService reports() {
        return reports;
    }

    public CrossServerChat crossChat() {
        return crossChat;
    }

    public PollService polls() {
        return polls;
    }

    public ChatModeration moderation() {
        return moderation;
    }

    public ChatChannels channels() {
        return channels;
    }

    public IpGuard ipGuard() {
        return ipGuard;
    }

    /** @return le depot SQL, ou null si la base est indisponible. */
    /** La base, ou null tant qu'elle n'est pas joignable. */
    public Database database() {
        return database;
    }

    public Repository repository() {
        return repository;
    }

    public boolean isDatabaseReady() {
        return repository != null && cache.isLoaded();
    }

    public boolean isStopping() {
        return stopping;
    }

    /** Ce serveur est-il actuellement le serveur primaire ? (voir PrimaryElection) */
    public static boolean isPrimary() {
        Bridge bridge = instance;
        return bridge != null && bridge.primary;
    }

    public static String serverId() {
        return BridgeConfig.SERVER_ID.get();
    }

    /** Execute une tache sur le thread principal apres un delai. */
    public void runOnMainLater(Runnable task, long delayMillis) {
        if (!stopping) {
            try {
                scheduler.schedule(() -> runOnMain(task), delayMillis, TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.RejectedExecutionException e) {
                if (!stopping) {
                    throw e;
                }
            }
        }
    }

    public void runOnMain(Runnable task) {
        if (!stopping) {
            server.execute(() -> {
                if (!stopping && instance == this && server.isSameThread() && server.getPlayerList() != null) {
                    task.run();
                }
            });
        }
    }

    /**
     * Retrouve un joueur par pseudo : d'abord parmi les connectes, puis dans la base partagee
     * (tous les joueurs passes sur un serveur Infinite Communications), enfin dans le cache de profils du serveur.
     */
    public CompletableFuture<PlayerRef> resolvePlayer(String name) {
        // La liste des joueurs ne se lit que sur le thread principal.
        CompletableFuture<PlayerRef> online = server.isSameThread()
                ? CompletableFuture.completedFuture(findOnline(name))
                : CompletableFuture.supplyAsync(() -> findOnline(name), server);
        return online.thenCompose(found -> {
            if (found != null || repository == null) {
                return CompletableFuture.completedFuture(found);
            }
            return findOffline(name);
        });
    }

    private PlayerRef findOnline(String name) {
        if (stopping || !server.isSameThread() || server.getPlayerList() == null) {
            return null;
        }
        ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        return player == null ? null : new PlayerRef(player.getUUID(), player.getGameProfile().getName());
    }

    private CompletableFuture<PlayerRef> findOffline(String name) {
        return repository.findPlayerByName(name).thenApply(found -> found.orElseGet(() -> {
            // Offline profile caches can fabricate UUIDs for names that never joined.
            if (!server.usesAuthentication()) return null;
            var cacheProfiles = server.getProfileCache();
            if (cacheProfiles == null) {
                return null;
            }
            return cacheProfiles.get(name).map(p -> new PlayerRef(p.getId(), p.getName())).orElse(null);
        }));
    }
}
