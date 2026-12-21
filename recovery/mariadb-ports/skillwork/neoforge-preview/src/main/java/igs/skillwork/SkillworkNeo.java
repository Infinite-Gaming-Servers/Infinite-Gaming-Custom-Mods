// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod("skillwork")
public final class SkillworkNeo {
    private static final Logger LOG = LoggerFactory.getLogger(SkillworkNeo.class);
    private static final int MAX_DROP_OBSERVATIONS = 256;
    private final ArrayDeque<Drop> drops = new ArrayDeque<>();
    private final Set<ItemEntity> seenDrops = Collections.newSetFromMap(new IdentityHashMap<>());
    private static SkillworkNeo loaded;
    private Session session;
    private record Session(MinecraftServer server, AwardWorker worker) { }
    private record Drop(ServerLevel level, ServerPlayer player, BlockPos pos, List<ItemEntity> entities) { }

    public SkillworkNeo() {
        loaded = this;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(this::started);
        bus.addListener(this::stopping);
        bus.addListener(this::tick);
        bus.addListener(this::commands);
        bus.addListener(EventPriority.LOWEST, this::onDrops);
        bus.addListener(EventPriority.HIGHEST, this::placed);
    }

    private void started(ServerStartedEvent event) {
        if (!event.getServer().isDedicatedServer() || !"1".equals(System.getenv("SKILLWORK_MINING_PREVIEW"))) return;
        final String host = setting("SKILLWORK_MARIADB_HOST"), schema = setting("SKILLWORK_MARIADB_SCHEMA");
        final String user = setting("SKILLWORK_MARIADB_USER"), password = setting("SKILLWORK_MARIADB_PASSWORD");
        final Path ca;
        final UUID world;
        final int port;
        try {
            ca = Path.of(setting("SKILLWORK_MARIADB_CA"));
            world = UUID.fromString(setting("SKILLWORK_WORLD"));
            port = Integer.parseInt(setting("SKILLWORK_MARIADB_PORT"));
        } catch (RuntimeException bad) {
            LOG.error("Skillwork mining stays disabled: incomplete settings");
            return;
        }
        begin(event.getServer(), host, port, schema, ca, user, password, world);
    }

    static SkillworkNeo loaded() { return loaded; }

    void begin(MinecraftServer server, String host, int port, String schema, Path ca, String user,
               String password, UUID world) {
        if (!server.isSameThread() || session != null) throw new IllegalStateException("Unexpected Skillwork start");
        session = new Session(server, new AwardWorker(() -> {
            var s = XpStore.open(host, port, schema, ca, user, password, world);
            return new AwardWorker.Ledger() {
                public long revision() throws SQLException { return s.revision(); }
                public XpStore.Result award(long r, XpStore.Award a) throws SQLException { return s.award(r, a); }
                public long balance(UUID player, XpStore.Skill skill) throws SQLException { return s.balance(player, skill); }
                public void close() throws SQLException { s.close(); }
            };
        }, cause -> {
            String code = cause instanceof SQLException sql ? sql.getSQLState() : null;
            Throwable detail = cause;
            // Type and SQLState are sufficient for operations; never log JDBC exceptions or URLs.
            while (detail.getCause() != null && detail.getCause() != detail) detail = detail.getCause();
            LOG.error("Skillwork MariaDB writer fenced (SQLState {}, cause {}); no XP until a clean restart",
                    code, detail.getClass().getSimpleName());
        }, 256));
    }

    boolean readyFor(MinecraftServer server) {
        return session != null && session.server() == server && session.worker().isReady();
    }

    boolean requestCommittedMining(ServerPlayer player, java.util.function.LongConsumer callback) {
        var active = session;
        UUID playerId = player.getUUID();
        return active != null && active.server() == player.getServer() && active.server().isSameThread()
                && active.worker().balance(playerId, XpStore.Skill.MINING,
                xp -> active.server().execute(() -> {
                    if (session == active && active.server().getPlayerList().getPlayer(playerId) == player) {
                        callback.accept(xp);
                    }
                }));

    }

    private static String setting(String key) {
        String value = System.getenv(key);
        return value == null ? "" : value;
    }

    private void stopping(ServerStoppingEvent event) {
        if (session != null && session.server() == event.getServer()) {
            var old = session;
            session = null;
            drops.clear();
            seenDrops.clear();
            old.worker().close();
        }
    }

    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("skillwork").then(Commands.literal("status").executes(ctx -> {
            boolean enabled = readyFor(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(() -> Component.literal(enabled
                    ? "Skillwork mining preview: MariaDB writer ready"
                    : "Skillwork mining preview: disabled or MariaDB unavailable"), false);
            return enabled ? 1 : 0;
        })).then(Commands.literal("mining").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            if (!requestCommittedMining(player,
                    xp -> player.sendSystemMessage(Component.literal("Skillwork mining XP: " + xp)))) {
                ctx.getSource().sendFailure(Component.literal("Skillwork MariaDB is unavailable or busy"));
                return 0;
            }
            return 1;
        })));
    }

    private void placed(BlockEvent.EntityPlaceEvent event) {
        if (session != null && event.getLevel() instanceof ServerLevel level
                && level.getServer() == session.server() && level.getServer().isSameThread()
                && miningOre(event.getPlacedBlock())) {
            // Conservative: even a canceled placement can blacklist a location, but never creates XP.
            PlacedMining.get(level).mark(event.getPos());
        }
    }

    private void onDrops(BlockDropsEvent event) {
        Session active = session;
        if (active == null || !active.worker().isReady() || event.isCanceled()
                || event.getLevel().getServer() != active.server() || drops.size() >= MAX_DROP_OBSERVATIONS
                || !(event.getBreaker() instanceof ServerPlayer player)
                || !active.server().isSameThread()) return;
        ServerLevel level = event.getLevel();
        if (MiningRules.eligible(miningOre(event.getState()), survival(player), player instanceof FakePlayer,
                !event.getTool().isEmpty() && event.getTool().isCorrectToolForDrops(event.getState()),
                PlacedMining.get(level).blocked(event.getPos()), !event.getDrops().isEmpty()) == 0) return;
        List<ItemEntity> entities = List.copyOf(event.getDrops());
        if (entities.size() > 32 || entities.stream().anyMatch(seenDrops::contains)) return;
        seenDrops.addAll(entities);
        drops.add(new Drop(level, player, event.getPos().immutable(), entities));
    }

    private static boolean miningOre(BlockState s) {
        return s.is(Blocks.COAL_ORE) || s.is(Blocks.DEEPSLATE_COAL_ORE)
                || s.is(Blocks.IRON_ORE) || s.is(Blocks.DEEPSLATE_IRON_ORE)
                || s.is(Blocks.COPPER_ORE) || s.is(Blocks.DEEPSLATE_COPPER_ORE)
                || s.is(Blocks.DIAMOND_ORE) || s.is(Blocks.DEEPSLATE_DIAMOND_ORE);
    }

    private static boolean survival(ServerPlayer player) {
        return player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL;
    }

    private void tick(ServerTickEvent.Post event) {
        Session active = session;
        if (active == null || event.getServer() != active.server()) return;
        while (!drops.isEmpty()) {
            Drop d = drops.remove();
            ServerPlayer player = d.player();
            if (active.server().getPlayerList().getPlayer(player.getUUID()) != player
                    || player.serverLevel() != d.level() || !survival(player)
                    || PlacedMining.get(d.level()).blocked(d.pos())
                    || d.entities().stream().noneMatch(ItemEntity::isAddedToLevel)) continue;
            UUID playerId = player.getUUID();
            active.worker().submit(new XpStore.Award(UUID.randomUUID(), playerId, XpStore.Skill.MINING, 50),
                    (award, result) -> {
                        if (result.outcome() != XpStore.Outcome.APPLIED) return;
                        active.server().execute(() -> {
                            if (session == active && active.server().getPlayerList().getPlayer(playerId) == player) {
                                player.sendSystemMessage(Component.literal("Skillwork: +50 mining XP (saved)"));
                            }
                        });
                    });
        }
        seenDrops.clear();
    }
}
