package com.infinitegamingservers.progression;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.types.InheritanceNode;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class ProgressionServer {
    private static final Logger LOG = LogUtils.getLogger();
    private final MinecraftServer server;
    private final Path configDirectory;
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Map<UUID, Integer> observed = new HashMap<>();
    private final Map<UUID, String> promotionNotices = new HashMap<>();
    private final Map<UUID, Boolean> guiPreferences = new HashMap<>();
    private Configuration configuration;
    private NetworkPlaytime network;
    private final java.util.Set<UUID> networkChecks = new java.util.HashSet<>();
    private boolean networkConfigured;
    private String validationError;
    private long nextCheck;
    private final ChunkAllowances chunks;
    private final java.util.function.Consumer<ServerPlayer> refreshName;
    private final java.util.Set<UUID> failed = new java.util.HashSet<>();

    ProgressionServer(MinecraftServer server, Path configDirectory, boolean ftbChunksInstalled, java.util.function.Consumer<ServerPlayer> refreshName) {
        this.server = server;
        this.configDirectory = configDirectory;
        this.chunks = new ChunkAllowances(ftbChunksInstalled);
        this.refreshName = refreshName;
        reload();
    }

    void startNetwork(Path stats) {
        networkConfigured = java.nio.file.Files.exists(configDirectory.resolve("network.json"));
        if (!networkConfigured) return;
        try {
            network = new NetworkPlaytime(configDirectory, stats, configuration.migrations().additionalTicks());
        } catch (Exception | LinkageError error) {
            LOG.error("Could not initialize network playtime", error);
        }
    }

    void stopNetwork() {
        if (network != null) network.close();
    }

    private Long qualifying(ServerPlayer player, int raw) {
        if (!networkConfigured) return configuration.migrations().qualifying(player.getUUID(), raw);
        return network == null ? null : network.total(player.getUUID());
    }

    boolean reload() {
        try {
            var candidate = Configuration.load(configDirectory);
            configuration = candidate;
            nextCheck = 0;
            LOG.info("Loaded progression settings from {}: {}", configDirectory.resolve("config.json"),
                    settingsSummary(candidate.settings()));
            reportValidation(api(), candidate.ranks());
            return true;
        } catch (IOException | RuntimeException error) {
            LOG.error("Failed to load Infinite Progression configuration", error);
            return false;
        }
    }

    void tick() {
        if (configuration == null) return;
        var players = server.getPlayerList().getPlayers();
        if (network != null) for (var player : players) network.tick(player, rawTicks(player));
        long now = Integer.toUnsignedLong(server.getTickCount());
        if (now < nextCheck) return;
        nextCheck = now + configuration.settings().intervalSeconds() * 20L;
        boolean checkpointed = network == null || network.checkpoint();
        for (var player : players) {
            if (network != null && checkpointed) network.record(player.getUUID(), rawTicks(player));
            if (configuration.settings().enabled() && configuration.settings().automatic()) {
                synchronize(player, false, false, null);
            }
        }
    }

    void login(ServerPlayer player) {
        if (network != null && network.checkpoint()) network.record(player.getUUID(), rawTicks(player));
        if (configuration != null) PackDelivery.push(player, configuration.gui().pack());
        refreshName.accept(player);
        if (configuration != null && configuration.settings().automatic()) {
            synchronize(player, false, configuration.settings().silentLogin(), null);
        }
    }

    void logout(ServerPlayer player) {
        if (network != null) network.finish(player.getUUID(), rawTicks(player));
        observed.remove(player.getUUID());
        promotionNotices.remove(player.getUUID());
        guiPreferences.remove(player.getUUID());
    }

    void synchronize(ServerPlayer player, boolean preview, boolean silent, CommandSourceStack reporter) {
        synchronize(player, preview, silent, reporter, null);
    }

    private void synchronize(ServerPlayer player, boolean preview, boolean silent, CommandSourceStack reporter,
                             java.sql.Connection promotionLock) {
        var settings = configuration;
        if (settings == null || !settings.settings().enabled()) {
            report(reporter, "Progression is disabled or configuration is unavailable.");
            return;
        }
        var api = api();
        if (!reportValidation(api, settings.ranks())) {
            report(reporter, validationError);
            return;
        }
        UUID id = player.getUUID();
        var user = api.getUserManager().getUser(id);
        if (failed.contains(id)) {
            report(reporter, "Review LuckPerms storage after the previous save failure.");
            return;
        }
        if (user == null) {
            report(reporter, "LuckPerms player data is still loading.");
            return;
        }
        if (pending.containsKey(id)) {
            report(reporter, "A playtime promotion is already being saved.");
            return;
        }
        var table = settings.ranks();
        var membership = LuckPermsRanks.inspect(user, table);
        int raw = rawTicks(player);
        Integer last = observed.get(id);
        Long ticks = qualifying(player, raw);
        if (ticks == null) {
            report(reporter, "Network playtime is synchronizing or unavailable.");
            return;
        }
        int target = table.eligible(ticks);
        var oldRank = table.ranks().get(membership.current());
        var nextRank = table.ranks().get(target);
        String change = oldRank.name() + " → " + nextRank.name();
        if (reporter != null) {
            report(reporter, "Playtime rank " + oldRank.name() + " · eligible rank " + nextRank.name()
                    + " · " + duration(ticks) + " qualifying");
        }
        if (last != null && raw < last) {
            promotionNotice(player, reporter, "Vanilla playtime decreased in this session. Review the player's statistics.", true);
            return;
        }
        if (!preview) observed.put(id, raw);
        if (target <= membership.current()) {
            if (!preview) promotionNotices.remove(id);
            report(reporter, "No playtime promotion is due.");
            return;
        }
        if (membership.conflicting()) {
            promotionNotice(player, reporter, change + " blocked by a temporary, contextual, negated, or transient playtime membership.", true);
            return;
        }
        if (LuckPermsRanks.changesProtectedTitle(api, user, table, nextRank)) {
            promotionNotice(player, reporter, change + " could override a staff or donor title. Review LuckPerms prefix and suffix priorities.", true);
            return;
        }
        if (preview || settings.settings().dryRun()) {
            promotionNotice(player, reporter, "Dry run: " + change, false);
            return;
        }

        if (network != null && promotionLock == null) {
            if (networkChecks.add(id)) synchronizeNetwork(player, silent, reporter, api);
            return;
        }
        String primary = user.getPrimaryGroup();
        var node = InheritanceNode.builder(nextRank.id()).build();
        if (!user.data().add(node).wasSuccessful()) {
            promotionNotice(player, reporter, change + ": LuckPerms rejected the new playtime membership.", true);
            return;
        }
        var removed = membership.editable().stream().filter(old -> user.data().remove(old).wasSuccessful()).toList();
        if (removed.size() != membership.editable().size()) {
            user.data().remove(node);
            removed.forEach(user.data()::add);
            promotionNotice(player, reporter, change + ": LuckPerms memberships changed during promotion. The next check can retry.", true);
            return;
        }

        // Weight-based primary groups recalculate when a rank changes. A stored primary
        // that still points to the removed playtime rank must move with that rank.
        String previousStoredPrimary = null;
        if (removed.stream().anyMatch(old -> old.getGroupName().equals(primary))) {
            user.getCachedData().invalidate();
            if (user.getPrimaryGroup().equals(primary)) {
                if (!user.setPrimaryGroup(nextRank.id()).wasSuccessful()) {
                    user.data().remove(node);
                    removed.forEach(user.data()::add);
                    promotionNotice(player, reporter, change + ": LuckPerms rejected the replacement playtime primary group.", true);
                    return;
                }
                previousStoredPrimary = primary;
            }
        }

        var operation = new Pending(user, node, removed, membership.current(), previousStoredPrimary, promotionLock);
        pending.put(id, operation);
        promotionNotices.remove(id);
        try {
            api.getUserManager().saveUser(user).whenComplete((result, error) ->
                    server.execute(() -> finish(id, operation, nextRank, settings.messages(), silent, reporter, error)));
        } catch (RuntimeException error) {
            finish(id, operation, nextRank, settings.messages(), silent, reporter, error);
        }
    }

    private void synchronizeNetwork(ServerPlayer player, boolean silent, CommandSourceStack reporter, LuckPerms api) {
        UUID id = player.getUUID();
        network.lockPromotion(id).whenComplete((lock, lockError) -> {
            if (lockError != null || lock == null) {
                server.execute(() -> {
                    networkChecks.remove(id);
                    if (lockError != null) promotionNotice(player, reporter, "Network promotion lock unavailable: " + lockError.getClass().getSimpleName(), true);
                });
                return;
            }
            api.getUserManager().loadUser(id).whenComplete((loaded, loadError) -> server.execute(() -> {
                networkChecks.remove(id);
                try {
                    if (loadError != null || loaded == null) {
                        promotionNotice(player, reporter, "Could not read current LuckPerms membership. The next check can retry.", true);
                    } else if (server.getPlayerList().getPlayer(id) == player) {
                        synchronize(player, false, silent, reporter, lock);
                    }
                } finally {
                    var operation = pending.get(id);
                    if (operation == null || operation.promotionLock() != lock) network.unlockPromotion(lock);
                }
            }));
        });
    }

    private void finish(UUID id, Pending operation, RankTable.Rank nextRank, Configuration.Messages messages,
                        boolean silent, CommandSourceStack reporter, Throwable error) {
        pending.remove(id, operation);
        if (operation.promotionLock() != null) network.unlockPromotion(operation.promotionLock());
        if (error != null) {
            failed.add(id);
            operation.removed().forEach(operation.user().data()::add);
            if (operation.previousStoredPrimary() != null) {
                operation.user().getCachedData().invalidate();
                if (operation.user().getPrimaryGroup().equals(operation.added().getGroupName())) {
                    operation.user().setPrimaryGroup(operation.previousStoredPrimary());
                }
            }
            operation.user().data().remove(operation.added());
            LOG.error("Could not save playtime promotion for {}", id, error);
            report(reporter, "LuckPerms failed to save the promotion. Check the server log and storage.");
            return;
        }
        var luckPerms = api();
        if (luckPerms != null && operation.promotionLock() != null) {
            luckPerms.getMessagingService().ifPresent(messaging -> messaging.pushUserUpdate(operation.user()));
        }
        LOG.info("Saved playtime promotion for {} to {}", id, nextRank.id());
        report(reporter, "Saved promotion to " + nextRank.name());
        var online = server.getPlayerList().getPlayer(id);
        if (online != null && configuration.integrations().ftbChunks()) chunks.refresh(online);
        if (online != null) refreshName.accept(online);
        if (online != null && !silent && !messages.promotion().isBlank()) {
            var message = Component.literal(messages.promotion()
                    .replace("{rank}", nextRank.name()).replace("{player}", online.getGameProfile().getName()));
            if (messages.broadcast()) server.getPlayerList().broadcastSystemMessage(message, false);
            else online.sendSystemMessage(message);
        }
    }

    void show(CommandSourceStack source, ServerPlayer player, boolean journey) {
        var api = api();
        var settings = configuration;
        if (settings == null || !reportValidation(api, settings.ranks())) {
            source.sendFailure(Component.literal("Rank information is currently unavailable."));
            return;
        }
        var user = api.getUserManager().getUser(player.getUUID());
        if (user == null) {
            source.sendFailure(Component.literal("Your LuckPerms data is loading. Try again shortly."));
            return;
        }
        var table = settings.ranks();
        var membership = LuckPermsRanks.inspect(user, table);
        Long ticks = qualifying(player, rawTicks(player));
        if (ticks == null) {
            source.sendFailure(Component.literal("Network playtime is synchronizing or unavailable."));
            return;
        }
        var current = table.ranks().get(membership.current());
        var progress = table.progress(membership.current(), ticks);
        if (journey) {
            for (var rank : table.ranks()) {
                report(source, rank.name() + " · " + rank.hours() + "h" + (rank.equals(current) ? " (current)" : ""));
            }
        } else {
            report(source, current.name() + " · " + duration(ticks) + " played");
            if (chunks.hasOpenParties()) {
                var live = chunks.read(player);
                if (live.claims() >= 0 && live.force() >= 0) {
                    report(source, "Claims · " + live.claimed() + " / " + live.claims()
                            + " · Force loads · " + live.forced() + " / " + live.force());
                }
            }
            if (membership.current() + 1 < table.ranks().size()) {
                var next = table.ranks().get(membership.current() + 1);
                report(source, String.format(java.util.Locale.ROOT, "%s · %.1f%% · %s remaining",
                        next.name(), progress.fraction() * 100, duration(progress.remaining())));
                var base = LuckPermsRanks.standard(api, current, user);
                var upcoming = LuckPermsRanks.standard(api, next, user);
                reportLimit(source, "Claim limit", base.claims(), upcoming.claims());
                reportLimit(source, "Force-load limit", base.forceLoads(), upcoming.forceLoads());
            } else {
                report(source, "Maximum rank reached.");
            }
        }
    }

    void inspect(CommandSourceStack source, ServerPlayer player) {
        long vanilla = rawTicks(player);
        long qualifying = configuration == null ? Math.max(0, vanilla)
                : configuration.migrations().qualifying(player.getUUID(), (int) vanilla);
        report(source, player.getGameProfile().getName() + " · vanilla ticks " + vanilla
                + " · qualifying ticks " + qualifying + " · migration offset " + (qualifying - Math.max(0, vanilla)));
        if (configuration != null) report(source, "Active settings: " + settingsSummary(configuration.settings()));
        if (networkConfigured) {
            Long total = network == null ? null : network.total(player.getUUID());
            report(source, "Network total: " + (total == null ? "synchronizing or unavailable" : duration(total)));
        }
        if (chunks.hasOpenParties()) {
            report(source, "Open Parties and Claims");
            chunks.read(player).lines().forEach(line -> report(source, line));
        }
        synchronize(player, true, true, source);
    }

    private void promotionNotice(ServerPlayer player, CommandSourceStack reporter, String message, boolean blocked) {
        if (reporter != null) {
            report(reporter, message);
        } else if (!message.equals(promotionNotices.put(player.getUUID(), message))) {
            if (blocked) LOG.warn("Playtime progression for {} ({}): {}", player.getGameProfile().getName(), player.getUUID(), message);
            else LOG.info("Playtime progression for {} ({}): {}", player.getGameProfile().getName(), player.getUUID(), message);
        }
    }

    private static String settingsSummary(Configuration.Settings settings) {
        return "enabled=" + settings.enabled() + ", automatic=" + settings.automatic()
                + ", dryRun=" + settings.dryRun() + ", interval=" + settings.intervalSeconds() + "s";
    }

    private boolean reportValidation(LuckPerms api, RankTable table) {
        String failure = api == null ? "LuckPerms API is unavailable" : LuckPermsRanks.validate(api, table);
        if (failure != null && !failure.equals(validationError)) LOG.warn("{}", failure);
        validationError = failure;
        return failure == null;
    }

    static LuckPerms api() {
        try {
            return LuckPermsProvider.get();
        } catch (IllegalStateException | LinkageError unavailable) {
            return null;
        }
    }

    static int rawTicks(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
    }

    private static void reportLimit(CommandSourceStack source, String label, int current, int next) {
        if (current >= 0 && next >= 0) report(source, label + " · " + current + " → " + next);
        else if (current >= 0) report(source, label + " · " + current);
        else if (next >= 0) report(source, "Next rank " + label.toLowerCase(java.util.Locale.ROOT) + " · " + next);
    }

    static String limit(int value) { return value < 0 ? "Unavailable" : Integer.toString(value); }

    static String duration(long ticks) {
        long minutes = ticks / 1_200;
        return (minutes / 1_440) + "d " + (minutes / 60 % 24) + "h " + (minutes % 60) + "m";
    }

    static void report(CommandSourceStack source, String message) {
        if (source != null) source.sendSuccess(() -> Component.literal(message), false);
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, java.util.function.Supplier<ProgressionServer> service) {
        if (dispatcher.getRoot().getChild("rank") == null) dispatcher.register(Commands.literal("rank").executes(context -> {
            service.get().open(context.getSource(), context.getSource().getPlayerOrException(), DashboardLayout.View.OVERVIEW);
            return 1;
        }));
        if (dispatcher.getRoot().getChild("ranks") == null) dispatcher.register(Commands.literal("ranks").executes(context -> {
            service.get().open(context.getSource(), context.getSource().getPlayerOrException(), DashboardLayout.View.JOURNEY);
            return 1;
        }));
        var admin = Commands.literal("infiniteprogression").requires(source -> source.hasPermission(3));
        admin.then(Commands.literal("reload").executes(context -> {
            boolean result = service.get().reload();
            report(context.getSource(), result ? "Progression configuration reloaded."
                    : "Reload failed. Check the server log.");
            return result ? 1 : 0;
        }));
        admin.then(Commands.literal("validate").executes(context -> {
            var instance = service.get();
            boolean valid = instance.configuration != null && instance.reportValidation(api(), instance.configuration.ranks());
            report(context.getSource(), valid ? "LuckPerms progression track is valid."
                    : instance.configuration == null ? "Progression configuration is unavailable." : instance.validationError);
            return valid ? 1 : 0;
        }));
        admin.then(Commands.literal("inspect").then(Commands.argument("player", EntityArgument.player())
                .executes(context -> {
                    service.get().inspect(context.getSource(), EntityArgument.getPlayer(context, "player"));
                    return 1;
                })));
        admin.then(Commands.literal("packstatus").then(Commands.argument("player", EntityArgument.player())
                .executes(context -> {
                    service.get().packStatus(context.getSource(), EntityArgument.getPlayer(context, "player"));
                    return 1;
                })));
        for (String action : java.util.List.of("sync", "dryrun")) {
            admin.then(Commands.literal(action).then(Commands.argument("players", EntityArgument.players())
                    .executes(context -> {
                        var players = EntityArgument.getPlayers(context, "players");
                        for (var player : players) service.get().synchronize(player, action.equals("dryrun"), true, context.getSource());
                        return players.size();
                    })));
        }
        var progression = Commands.literal("progression");
        for (var view : java.util.List.of(DashboardLayout.View.OVERVIEW, DashboardLayout.View.JOURNEY, DashboardLayout.View.BENEFITS)) {
            String name = view == DashboardLayout.View.OVERVIEW ? "rank" : view == DashboardLayout.View.JOURNEY ? "ranks" : "benefits";
            progression.then(Commands.literal(name).executes(context -> {
                service.get().open(context.getSource(), context.getSource().getPlayerOrException(), view);
                return 1;
            }));
        }
        progression.then(Commands.literal("gui").executes(context ->
                service.get().preferGui(context.getSource(), context.getSource().getPlayerOrException(), true)));
        progression.then(Commands.literal("chat").executes(context ->
                service.get().preferGui(context.getSource(), context.getSource().getPlayerOrException(), false)));
        progression.then(Commands.literal("refresh").then(Commands.argument("page", IntegerArgumentType.integer(0))
                .executes(context -> service.get().reopen(context.getSource(), IntegerArgumentType.getInteger(context, "page"), null))));
        progression.then(Commands.literal("rankdetail").then(Commands.argument("rank", StringArgumentType.word())
                .executes(context -> service.get().reopen(context.getSource(), RankHomePages.RANKS,
                        StringArgumentType.getString(context, "rank")))));
        dispatcher.register(progression);
        dispatcher.register(admin);
    }

    private void open(CommandSourceStack source, ServerPlayer player, DashboardLayout.View view) {
        if (graphical(player)) {
            RankHomeReader.open(player, dashboard(player), RankHomePages.firstPage(view), null);
        } else {
            show(source, player, view == DashboardLayout.View.JOURNEY);
            if (view == DashboardLayout.View.BENEFITS && configuration != null && !chunks.hasOpenParties() && configuration.integrations().ftbChunks()) {
                chunks.read(player).lines().forEach(line -> report(source, line));
            }
            if (configuration != null && configuration.gui().enabled()
                    && !Boolean.FALSE.equals(guiPreferences.get(player.getUUID()))) {
                var link = Component.literal("[Open dashboard]").withStyle(style -> style
                        .withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/progression gui"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal("Use the IGS resource pack enabled on your client."))));
                source.sendSuccess(() -> Component.literal("IGS Resources enabled locally? ").append(link), false);
            }
        }
    }

    private int reopen(CommandSourceStack source, int page, String detail) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        if (!graphical(player)) {
            show(source, player, false);
            return 1;
        }
        RankHomeReader.open(player, dashboard(player), page, detail);
        return 1;
    }

    private int preferGui(CommandSourceStack source, ServerPlayer player, boolean displayGui) {
        if (displayGui && (configuration == null || !configuration.gui().enabled())) {
            source.sendFailure(Component.literal("The progression dashboard is disabled."));
            return 0;
        }
        guiPreferences.put(player.getUUID(), displayGui);
        open(source, player, DashboardLayout.View.OVERVIEW);
        return 1;
    }

    boolean graphical(ServerPlayer player) {
        if (configuration == null || !configuration.gui().enabled()) return false;
        Boolean preference = guiPreferences.get(player.getUUID());
        return preference != null ? preference
                : configuration.gui().assumeLocalPack() || PackDelivery.loaded(player, configuration.gui().pack());
    }

    private void packStatus(CommandSourceStack source, ServerPlayer player) {
        if (configuration == null) {
            source.sendFailure(Component.literal("Progression configuration is unavailable."));
            return;
        }
        var gui = configuration.gui();
        report(source, "Dashboard for " + player.getGameProfile().getName() + " · "
                + (graphical(player) ? "graphical" : "chat") + " · " + PackDelivery.status(player, gui.pack()));
        if (gui.assumeLocalPack()) report(source, "Server configuration assumes players enabled IGS Resources locally.");
        Boolean preference = guiPreferences.get(player.getUUID());
        if (preference != null) report(source, preference ? "Session preference: local pack GUI." : "Session preference: chat.");
    }

    Dashboard dashboard(ServerPlayer player) {
        var api = api();
        var settings = configuration;
        if (settings == null || !reportValidation(api, settings.ranks())) return null;
        var user = api.getUserManager().getUser(player.getUUID());
        if (user == null) return null;
        var table = settings.ranks();
        var operation = pending.get(player.getUUID());
        int current = operation == null ? LuckPermsRanks.inspect(user, table).current() : operation.previousRank();
        Long ticks = qualifying(player, rawTicks(player));
        if (ticks == null) return null;
        var progression = settings.settings();
        return new Dashboard(table.ranks(), table.ranks().stream().map(rank -> LuckPermsRanks.standard(api, rank, user)).toList(),
                current, ticks, table.progress(current, ticks), operation != null,
                progression.enabled() && progression.automatic() && !progression.dryRun(),
                chunks.hasOpenParties() || settings.integrations().ftbChunks() ? chunks.read(player) : ChunkAllowances.UNAVAILABLE);
    }

    record Dashboard(java.util.List<RankTable.Rank> ranks, java.util.List<LuckPermsRanks.Limit> limits,
                     int current, long ticks, RankTable.Progress progress, boolean pending, boolean automatic,
                     ChunkAllowances.Snapshot effective) {}

    private record Pending(User user, InheritanceNode added, java.util.List<InheritanceNode> removed, int previousRank,
                           String previousStoredPrimary, java.sql.Connection promotionLock) {}
}
