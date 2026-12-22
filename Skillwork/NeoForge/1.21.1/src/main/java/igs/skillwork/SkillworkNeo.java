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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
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
    private record Drop(ServerLevel level, ServerPlayer player, BlockPos pos, GatheringCatalog.Entry entry, List<ItemEntity> entities) { }

    public SkillworkNeo() {
        loaded = this;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(this::started);
        bus.addListener(TimberHarvest::load);
        bus.addListener(DirtTreasures::permissions);
        bus.addListener(TimberHarvest::unload);
        bus.addListener(this::stopping);
        bus.addListener(this::tick);
        bus.addListener(this::commands);
        bus.addListener(EventPriority.LOWEST, this::onDrops);
        bus.addListener(EventPriority.HIGHEST, this::placed);
        bus.addListener(EventPriority.HIGHEST, this::piston);
    }

    private void started(ServerStartedEvent event) {
        if (!event.getServer().isDedicatedServer() || !"1".equals(System.getenv("SKILLWORK_GATHERING_PREVIEW"))) return;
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
            LOG.error("Skillwork gathering stays disabled: incomplete settings");
            return;
        }
        begin(event.getServer(), host, port, schema, ca, user, password, world);
    }

    static SkillworkNeo loaded() { return loaded; }

    void begin(MinecraftServer server, String host, int port, String schema, Path ca, String user,
               String password, UUID world) {
        if (!server.isSameThread() || session != null) throw new IllegalStateException("Unexpected Skillwork start");
        TimberHarvest.start();
        session = new Session(server, new AwardWorker(() -> {
            var s = XpStore.open(host, port, schema, ca, user, password, world);
            return new AwardWorker.Ledger() {
                public long revision() throws SQLException { return s.revision(); }
                public boolean availableGiga() throws SQLException {return s.availableGiga();}
                public GigaDrill.Result awardDirt(long r,XpStore.Award a,GigaDrill.Request request)throws SQLException{return s.award(r,a,request);}
                public XpStore.Result award(long r, XpStore.Award a) throws SQLException { return s.award(r, a); }
                public long balance(UUID player, XpStore.Skill skill) throws SQLException { return s.balance(player, skill); }
                public java.util.Map<XpStore.Skill, Long> balances(UUID player) throws SQLException {
                    return s.balances(player);
                }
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

    boolean gigaReady(MinecraftServer s){return session!=null&&session.server()==s&&session.worker().gigaReady();}
    boolean readyFor(MinecraftServer server) {
        return session != null && session.server() == server && session.worker().isReady();
    }

    boolean requestCommittedXp(ServerPlayer player, XpStore.Skill skill, java.util.function.LongConsumer callback) {
        var active = session;
        UUID playerId = player.getUUID();
        return active != null && active.server() == player.getServer() && active.server().isSameThread()
                && active.worker().balance(playerId, skill,
                xp -> active.server().execute(() -> {
                    if (session == active && active.server().getPlayerList().getPlayer(playerId) == player) {
                        callback.accept(xp);
                    }
                }));

    }

    private boolean requestProfile(ServerPlayer player, XpStore.Skill skill) {
        var active = session;
        if (active == null || active.server() != player.getServer() || !active.server().isSameThread()
                || player.getClass() != ServerPlayer.class || !active.worker().isReady()) return false;
        var owner = player.getUUID();
        var connection = player.connection;
        var level = player.serverLevel();
        if (!GatheringProfile.sameRecipient(player, active.server().getPlayerList().getPlayer(owner),
                connection, player.connection, level, player.serverLevel())) return false;
        return active.worker().profile(owner, rows -> {
            var text = skill == null ? GatheringProfile.display(rows) : "Skillwork " + GatheringProfile.line(skill, rows);
            active.server().execute(() -> {
                if (session == active && active.worker().isReady() && GatheringProfile.sameRecipient(player,
                        active.server().getPlayerList().getPlayer(owner), connection, player.connection,
                        level, player.serverLevel())) player.sendSystemMessage(Component.literal(text));
            });
        });
    }

    private int progress(net.minecraft.commands.CommandSourceStack source, XpStore.Skill skill)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        if (requestProfile(player, skill)) return 1;
        source.sendFailure(Component.literal("Skillwork MariaDB is unavailable or busy"));
        return 0;
    }

    private static String setting(String key) {
        String value = System.getenv(key);
        return value == null ? "" : value;
    }

    private void stopping(ServerStoppingEvent event) {
        if (session != null && session.server() == event.getServer()) {
            var old = session;
            session = null;
            GigaGrip.close(event.getServer());
            DirtTreasures.close(event.getServer());
            TimberHarvest.stop();
            drops.clear();
            seenDrops.clear();
            old.worker().close();
        }
    }

    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("skillwork").then(Commands.literal("status").executes(ctx -> {
            boolean enabled = readyFor(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(() -> Component.literal(enabled
                    ? "Skillwork gathering preview: MariaDB writer ready"
                    : "Skillwork gathering preview: disabled or MariaDB unavailable"), false);
            return enabled ? 1 : 0;
        })));
        var root = event.getDispatcher().getRoot().getChild("skillwork");
        root.addChild(Commands.literal("levels").executes(ctx -> progress(ctx.getSource(), null)).build());
        root.addChild(Commands.literal("gigadrill").executes(ctx->{
            boolean active=gigaReady(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(()->Component.literal(active
                ?"Giga Drill: right-click air with a plain iron shovel and empty offhand; dig fresh Dirt within four seconds. Minimum Excavation level: "+GigaDrill.MIN_LEVEL+". Permission and the saved cooldown are checked on the dig."
                :"Giga Drill: disabled or its optional MariaDB ledger is unavailable."),false);return active?1:0;
        }).build());
        var single = Commands.literal("level");
        for (XpStore.Skill skill : XpStore.Skill.values()) {
            String label = GatheringProfile.label(skill);
            single.then(Commands.literal(label).executes(ctx -> progress(ctx.getSource(), skill)));
            root.addChild(Commands.literal(label).executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                if (!requestCommittedXp(player, skill,
                        xp -> player.sendSystemMessage(Component.literal("Skillwork " + label + " XP: " + xp)))) {
                    ctx.getSource().sendFailure(Component.literal("Skillwork MariaDB is unavailable or busy"));
                    return 0;
                }
                return 1;
            }).build());
        }
        root.addChild(single.build());
    }

    private void placed(BlockEvent.EntityPlaceEvent event) {
        if (session != null && event.getLevel() instanceof ServerLevel level
                && level.getServer() == session.server() && level.getServer().isSameThread()
                && catalog(event.getPlacedBlock()) != null) {
            // Conservative: even a canceled placement can blacklist a location, but never creates XP.
            PlacedMining.get(level).mark(event.getPos());
        }
    }

    private void piston(PistonEvent.Pre event) {
        if (session == null || !(event.getLevel() instanceof ServerLevel level)
                || level.getServer() != session.server() || !level.getServer().isSameThread()) return;
        var movement = event.getStructureHelper();
        if (movement == null || !movement.resolve()) return;
        var direction = event.getPistonMoveType().isExtend
                ? event.getDirection() : event.getDirection().getOpposite();
        for (BlockPos old : movement.getToPush()) {
            if (catalog(level.getBlockState(old)) != null) {
                PlacedMining.get(level).mark(old);
                PlacedMining.get(level).mark(old.relative(direction));
            }
        }
    }

    private void onDrops(BlockDropsEvent event) {
        Session active = session;
        if (active == null || !active.worker().isReady() || event.isCanceled()
                || event.getLevel().getServer() != active.server() || drops.size() >= MAX_DROP_OBSERVATIONS
                || !(event.getBreaker() instanceof ServerPlayer player)
                || !active.server().isSameThread()) return;
        ServerLevel level = event.getLevel();
        if (TimberHarvest.tracks(event.getState())) return; // Provenance-checked harvest owns these materials, including the native ore catalog.
        var entry = catalog(event.getState());
        if (GatheringCatalog.eligible(entry, survival(player), player instanceof FakePlayer,
                rightTool(entry, event.getTool(), event.getState()),
                PlacedMining.get(level).blocked(event.getPos()), !event.getDrops().isEmpty()) == 0) return;
        List<ItemEntity> entities = List.copyOf(event.getDrops());
        if (entities.size() > 32 || entities.stream().anyMatch(seenDrops::contains)) return;
        seenDrops.addAll(entities);
        drops.add(new Drop(level, player, event.getPos().immutable(), entry, entities));
    }

    void timber(ServerLevel level,ServerPlayer player,BlockPos pos,BlockState observed) {
        var active=session; var entry=catalog(observed);
        if(active==null||!readyFor(level.getServer())||entry==null
                ||!TimberHarvest.tracks(observed)||PlacedMining.get(level).blocked(pos))return;
        UUID receipt=GatheringCatalog.anchoredBlockReceipt(level.dimension().location().toString(),pos.asLong());
        if(observed.is(net.minecraft.world.level.block.Blocks.DIRT)&&DirtTreasures.ENABLED
                &&player.getMainHandItem().is(net.minecraft.world.item.Items.IRON_SHOVEL)){
            if(entry.skill()==XpStore.Skill.EXCAVATION&&entry.xp()==40)
                DirtTreasures.accepted(active.worker(),level,player,pos,new XpStore.Award(receipt,player.getUUID(),entry.skill(),entry.xp()));
            return;
        }
        if(entry.skill()==XpStore.Skill.WOODCUTTING || TimberHarvest.ore(observed)&&entry.skill()==XpStore.Skill.MINING || TimberHarvest.dig(observed)&&entry.skill()==XpStore.Skill.EXCAVATION)submit(active,player,receipt,entry.skill(),entry.xp());
    }

    private static GatheringCatalog.Entry catalog(BlockState state) {
        return GatheringCatalog.block(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    private static boolean rightTool(GatheringCatalog.Entry entry, ItemStack item, BlockState state) {
        if (entry == null) return false;
        return switch (entry.tool()) {
            case PICKAXE -> item.is(ItemTags.PICKAXES) && item.isCorrectToolForDrops(state);
            case AXE -> item.is(ItemTags.AXES) && item.isCorrectToolForDrops(state);
            case SHOVEL -> item.is(ItemTags.SHOVELS) && item.isCorrectToolForDrops(state);
            case HAND_OR_TOOL -> true;
        };
    }

    // Called only by the post-success native FishingHook loot-entity operation.
    public static void nativeFishAccepted(FishingHook hook, Entity entity) {
        SkillworkNeo mod = loaded;
        if (mod != null && entity instanceof ItemEntity fish && hook.getPlayerOwner() instanceof ServerPlayer player) {
            int xp = GatheringCatalog.fish(BuiltInRegistries.ITEM.getKey(fish.getItem().getItem()).toString());
            Session active = mod.session;
            if (xp > 0 && active != null && active.server().isSameThread() && survival(player)
                    && !(player instanceof FakePlayer) && !hook.isRemoved() && player.fishing == hook
                    && hook.level() == player.serverLevel()
                    && active.server().getPlayerList().getPlayer(player.getUUID()) == player) {
                mod.submit(active, player, GatheringCatalog.fishingReceipt(hook.getUUID()), XpStore.Skill.FISHING, xp);
            }
        }
    }

    private static boolean survival(ServerPlayer player) {
        return player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL;
    }

    private void tick(ServerTickEvent.Post event) {
        Session active = session;
        if (active == null || event.getServer() != active.server()) return;
        GigaGrip.tick(event.getServer());
        DirtTreasures.tick(event.getServer());
        while (!drops.isEmpty()) {
            Drop d = drops.remove();
            ServerPlayer player = d.player();
            if (active.server().getPlayerList().getPlayer(player.getUUID()) != player
                    || player.serverLevel() != d.level() || !survival(player)
                    || PlacedMining.get(d.level()).blocked(d.pos())
                    || d.entities().stream().noneMatch(ItemEntity::isAddedToLevel)) continue;
            UUID receipt = GatheringCatalog.anchoredBlockReceipt(d.level().dimension().location().toString(),
                    d.pos().asLong());
            submit(active, player, receipt, d.entry().skill(), d.entry().xp());
        }
        seenDrops.clear();
    }

    private void submit(Session active, ServerPlayer player, UUID receipt, XpStore.Skill skill, long xp) {
        UUID playerId = player.getUUID();
        active.worker().submit(new XpStore.Award(receipt, playerId, skill, xp), (award, result) -> {
            if (result.outcome() != XpStore.Outcome.APPLIED) return;
            active.server().execute(() -> {
                if (session == active && active.server().getPlayerList().getPlayer(playerId) == player) {
                    player.sendSystemMessage(Component.literal("Skillwork: +" + xp + " "
                            + skill.name().toLowerCase(java.util.Locale.ROOT) + " XP (saved)"));
                }
            });
        });
    }
}
