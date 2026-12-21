package com.infinitegamingservers.prism;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntBiFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

final class PrismAudit {
    private static final int PLAN_LIMIT = 4096;
    private static final long PREVIEW_LIFETIME = 120_000;
    private final MinecraftServer server;
    private final ClaimDetection claims;
    private final AuditJournal journal;
    private final LookupPages<AuditJournal.Entry> pages = new LookupPages<>(System::nanoTime);
    private final InspectionWands wands = new InspectionWands(System::nanoTime);
    private final Map<String, Plan> previews = new HashMap<>();
    private final Map<String, Plan> restores = new HashMap<>();
    private Job job;
    private boolean queryPending;

    PrismAudit(MinecraftServer server, ClaimDetection claims, AuditJournal journal) {
        this.server = server;
        this.claims = claims;
        this.journal = journal;
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("prism").requires(source ->
                PrismPermission.CLAIMS.allows(source) || PrismPermission.LOOKUP.allows(source)
                    || PrismPermission.ROLLBACK.allows(source) || PrismPermission.RESTORE.allows(source))
            .then(Commands.literal("claims").requires(PrismPermission.CLAIMS::allows)
                .executes(ctx -> invoke(ctx, PrismAudit::showClaims)))
            .then(Commands.literal("lookup").requires(PrismPermission.LOOKUP::allows)
                .then(area(false))
                .then(Commands.literal("where").then(Commands.argument("selectors", StringArgumentType.greedyString())
                    .executes(ctx -> invoke(ctx, (audit, source) ->
                        audit.lookupWhere(source, StringArgumentType.getString(ctx, "selectors")))))))
            .then(Commands.literal("page").requires(PrismPermission.LOOKUP::allows)
                .then(Commands.argument("page", IntegerArgumentType.integer(1, LookupPages.MAX_PAGES))
                    .executes(ctx -> invoke(ctx, (audit, source) ->
                        audit.showPage(source, IntegerArgumentType.getInteger(ctx, "page"))))))
            .then(Commands.literal("wand")
                .then(Commands.literal("off").executes(ctx -> invoke(ctx, (audit, source) -> audit.setWand(source, null))))
                .then(Commands.literal("clicked").requires(PrismPermission.LOOKUP::allows)
                    .executes(ctx -> invoke(ctx, (audit, source) -> audit.setWand(source, InspectionWands.Mode.CLICKED))))
                .then(Commands.literal("adjacent").requires(PrismPermission.LOOKUP::allows)
                    .executes(ctx -> invoke(ctx, (audit, source) -> audit.setWand(source, InspectionWands.Mode.ADJACENT)))))
            .then(Commands.literal("rollback").requires(PrismPermission.ROLLBACK::allows)
                .then(Commands.literal("preview").then(area(true)))
                .then(Commands.literal("confirm").executes(ctx -> invoke(ctx, (audit, source) -> audit.start(source, false, false))))
                .then(Commands.literal("confirm-claimed").requires(PrismPermission.ROLLBACK_CLAIMED::allows)
                    .executes(ctx -> invoke(ctx, (audit, source) -> audit.start(source, false, true)))))
            .then(Commands.literal("restore").requires(PrismPermission.RESTORE::allows)
                .then(Commands.literal("last").executes(ctx -> invoke(ctx, (audit, source) -> audit.start(source, true, false))))
                .then(Commands.literal("last-claimed").requires(PrismPermission.RESTORE_CLAIMED::allows)
                    .executes(ctx -> invoke(ctx, (audit, source) -> audit.start(source, true, true))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> area(boolean rollback) {
        var minutes = Commands.argument("minutes", IntegerArgumentType.integer(1, 10080))
            .then(Commands.argument("player", StringArgumentType.word())
                .executes(ctx -> query(ctx, rollback, StringArgumentType.getString(ctx, "player"))));
        if (!rollback) minutes.executes(ctx -> query(ctx, false, null));
        return Commands.argument("radius", IntegerArgumentType.integer(1, 128)).then(minutes);
    }

    private static int query(CommandContext<CommandSourceStack> context, boolean rollback, String player) {
        return invoke(context, (audit, source) -> audit.query(source,
            IntegerArgumentType.getInteger(context, "radius"),
            IntegerArgumentType.getInteger(context, "minutes"), player, rollback));
    }

    private static int invoke(CommandContext<CommandSourceStack> ctx,
            ToIntBiFunction<PrismAudit, CommandSourceStack> command) {
        CommandSourceStack source = ctx.getSource();
        Prism prism = Prism.get(source.getServer());
        return prism == null ? 0 : command.applyAsInt(prism.audit, source);
    }

    private int showClaims(CommandSourceStack source) {
        BlockPos pos = position(source);
        ServerLevel level = source.getLevel();
        if (!level.hasChunkAt(pos)) return say(source, "Prism can inspect claims only in loaded chunks.");
        return say(source, "Prism claims: " + claims.at(level, pos).describe());
    }

    void record(AuditCapture.Action action) {
        long now = System.currentTimeMillis();
        String player = action.player().getGameProfile().getName();
        String uuid = action.player().getUUID().toString();
        List<AuditJournal.Entry> entries = new ArrayList<>();
        action.changes().forEach((location, before) -> {
            var level = location.level();
            var pos = location.pos();
            if (!level.hasChunkAt(pos)) return;
            BlockState after = level.getBlockState(pos);
            if (after == before) return;
            String kind = before.isAir() ? "PLACE" : after.isAir() ? "BREAK" : "CHANGE";
            entries.add(entry(now, player, uuid, kind, level, pos, encode(before), encode(after),
                claims.at(level, pos)));
        });
        journal.append(entries);
    }

    private int query(CommandSourceStack source, int radius, int minutes, String player, boolean rollback) {
        return query(source, radius, minutes, player, rollback, null, false);
    }

    private int lookupWhere(CommandSourceStack source, String selectors) {
        LookupSelectors parsed;
        try {
            parsed = LookupSelectors.parse(selectors);
        } catch (IllegalArgumentException invalid) {
            return say(source, invalid.getMessage());
        }
        return query(source, parsed.radius(), parsed.minutes(), parsed.player(), false, parsed.action(), true);
    }

    private int query(CommandSourceStack source, int radius, int minutes, String player,
            boolean rollback, String action, boolean matchUuid) {
        if (queryPending) return say(source, "Another Prism query is running.");
        if (rollback && !journal.healthy()) return say(source, "Rollback is paused because an audit write failed.");
        long now = System.currentTimeMillis();
        ServerLevel level = source.getLevel();
        BlockPos pos = position(source);
        final ServerPlayer paged = !rollback && matchUuid && source.getEntity() instanceof ServerPlayer lookupPlayer
            ? lookupPlayer : null;
        if (paged != null) pages.clear(paged.getUUID());
        var filter = new AuditJournal.Query(now - minutes * 60_000L, now, dimension(level),
            pos.getX(), pos.getY(), pos.getZ(), radius, rollback ? null : player,
            rollback ? 50_000 : (paged != null ? LookupPages.MAX_ROWS + 1 : 15), rollback, action, matchUuid);
        if (rollback) previews.remove(actor(source));
        queryPending = journal.query(filter, (entries, error) -> server.execute(() -> {
            queryPending = false;
            if (Prism.get(server) == null || !rollback && !mayReturnLookup(source, level)) return;
            if (error != null) {
                Prism.LOG.warn("Prism query failed", error);
                say(source, "Prism query failed. " + error.getMessage());
            } else if (rollback) {
                preview(source, player, entries);
            } else if (paged != null) {
                pages.replace(paged.getUUID(), paged, level, entries, entries.size() > LookupPages.MAX_ROWS);
                var first = pages.get(paged.getUUID(), paged, level, 1, true);
                if (first == null) paged.sendSystemMessage(Component.literal("Prism found 0 recent matching changes."));
                else sendPage(paged, first);
            } else {
                show(source, entries);
            }
        }));
        return say(source, queryPending ? "Searching Prism history." : "Prism journal is busy.");
    }

    private boolean mayReturnLookup(CommandSourceStack source, ServerLevel requestedLevel) {
        if (!PrismPermission.LOOKUP.allows(source)) return false;
        if (!(source.getEntity() instanceof ServerPlayer player)) return true;
        if (server.getPlayerList().getPlayer(player.getUUID()) != player) return false;
        CommandSourceStack current = player.createCommandSourceStack();
        return current.getLevel() == requestedLevel && PrismPermission.LOOKUP.allows(current);
    }

    private int setWand(CommandSourceStack source, InspectionWands.Mode mode) {
        if (!(source.getEntity() instanceof ServerPlayer player)
                || server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return say(source, "The Prism wand is available only to connected players.");
        }
        if (mode == null) {
            wands.off(player.getUUID());
            return say(source, "Prism inspection wand off.");
        }
        if (!mayReturnLookup(source, source.getLevel()) || player.isSpectator()) return 0;
        wands.arm(player.getUUID(), player, source.getLevel(), mode);
        return say(source, "Prism inspection wand armed for ten minutes. Right-click with a stick in your main hand to inspect the "
            + (mode == InspectionWands.Mode.CLICKED ? "clicked block." : "block beyond the clicked face.")
            + " Use /prism wand off to restore ordinary stick use.");
    }

    boolean inspectWand(ServerPlayer player, Level suppliedLevel, ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !stack.is(Items.STICK) || !wands.armed(player.getUUID())) return false;
        CommandSourceStack current = player.createCommandSourceStack();
        ServerLevel level = current.getLevel();
        boolean allowed = suppliedLevel == level && !player.isSpectator() && mayReturnLookup(current, level);
        var attempt = wands.rightClick(player.getUUID(), player, level, true, allowed);
        if (attempt.decision() == InspectionWands.Decision.PASS) return false;
        if (attempt.decision() == InspectionWands.Decision.REFUSE) {
            player.sendSystemMessage(Component.literal("Prism inspection wand no longer active."));
            return true;
        }
        BlockPos clicked = hit.getBlockPos();
        BlockPos target = attempt.arm().mode() == InspectionWands.Mode.CLICKED ? clicked : clicked.relative(hit.getDirection());
        if (!level.isInWorldBounds(clicked) || !level.isInWorldBounds(target) || !level.hasChunkAt(clicked)
                || !level.hasChunkAt(target) || player.getEyePosition().distanceToSqr(Vec3.atCenterOf(clicked)) > 36.0) {
            player.sendSystemMessage(Component.literal("Prism can inspect only an in-range loaded block."));
            return true;
        }
        if (queryPending) {
            player.sendSystemMessage(Component.literal("Another Prism query is running."));
            return true;
        }
        long now = System.currentTimeMillis();
        var filter = new AuditJournal.Query(now - 259_200_000L, now, dimension(level), target.getX(), target.getY(), target.getZ(), 0,
            null, 15, false);
        queryPending = journal.query(filter, (entries, error) -> server.execute(() -> {
            queryPending = false;
            if (Prism.get(server) == null) return;
            CommandSourceStack latest = player.createCommandSourceStack();
            if (!wands.mayReturn(player.getUUID(), player, latest.getLevel(), attempt.arm(),
                    !player.isSpectator() && mayReturnLookup(latest, level))) return;
            if (error != null) {
                Prism.LOG.warn("Prism wand query failed", error);
                player.sendSystemMessage(Component.literal("Prism inspection could not read the audit journal."));
                return;
            }
            player.sendSystemMessage(Component.literal("Prism inspection at [" + target.getX() + ", " + target.getY() + ", "
                + target.getZ() + "]: " + entries.size() + " recent matching changes."));
            for (int i = entries.size() - 1; i >= 0; i--) player.sendSystemMessage(Component.literal(describe(entries.get(i))));
        }));
        if (!queryPending) player.sendSystemMessage(Component.literal("Prism journal is busy."));
        return true;
    }

    private int showPage(CommandSourceStack source, int number) {
        if (!(source.getEntity() instanceof ServerPlayer player)) return say(source, "Prism pages are available only to players.");
        boolean current = mayReturnLookup(source, source.getLevel());
        var page = pages.get(player.getUUID(), player, source.getLevel(), number, current);
        if (!current) return 0;
        if (page == null) return say(source, "That Prism lookup page is unavailable. Run a fresh /prism lookup where.");
        sendPage(player, page);
        return 1;
    }

    private void sendPage(ServerPlayer player, LookupPages.Page<AuditJournal.Entry> page) {
        String cap = page.clipped() ? "; more matches omitted, narrow the lookup" : " matching changes";
        player.sendSystemMessage(Component.literal("Prism page " + page.number() + "/" + page.count()
            + ": " + page.retained() + " retained" + cap + "."));
        for (var entry : page.rows()) player.sendSystemMessage(Component.literal(describe(entry)));
    }

    private static String describe(AuditJournal.Entry entry) {
        return Instant.ofEpochMilli(entry.time()) + " " + entry.player() + " " + entry.kind()
            + " [" + entry.x() + ", " + entry.y() + ", " + entry.z() + "] "
            + entry.before() + " -> " + entry.after() + " | " + entry.claims();
    }

    private void show(CommandSourceStack source, List<AuditJournal.Entry> entries) {
        say(source, "Prism found " + entries.size() + " recent matching changes.");
        for (int i = entries.size() - 1; i >= 0; i--) {
            var entry = entries.get(i);
            say(source, describe(entry));
        }
    }

    private void preview(CommandSourceStack source, String player, List<AuditJournal.Entry> entries) {
        Map<BlockPos, Edit> planned = new LinkedHashMap<>();
        Set<BlockPos> blocked = new HashSet<>();
        for (int i = entries.size() - 1; i >= 0; i--) {
            var entry = entries.get(i);
            BlockPos pos = new BlockPos(entry.x(), entry.y(), entry.z());
            if (blocked.contains(pos)) continue;
            Edit next = planned.get(pos);
            if (!entry.player().equalsIgnoreCase(player) || entry.kind().equals("ROLLBACK")
                    || entry.kind().equals("RESTORE") || next != null && !next.replacement().equals(entry.after())) {
                blocked.add(pos);
                continue;
            }
            planned.put(pos, new Edit(pos, next == null ? entry.after() : next.expected(), entry.before()));
        }
        List<Edit> edits = planned.values().stream().filter(edit -> !edit.expected().equals(edit.replacement())).toList();
        if (edits.isEmpty() || edits.size() > PLAN_LIMIT) {
            say(source, edits.isEmpty() ? "No matching block changes can be rolled back."
                : "Too many rollback candidates. Narrow the radius or time window.");
            return;
        }
        previews.put(actor(source), new Plan(source.getLevel(), edits, System.currentTimeMillis() + PREVIEW_LIFETIME));
        say(source, "Rollback preview for " + player + " has " + edits.size() + " candidate blocks."
            + " Run /prism rollback confirm within two minutes. Use confirm-claimed to include detected claims.");
    }

    private int start(CommandSourceStack source, boolean restore, boolean includeClaims) {
        if (job != null) return say(source, "A Prism edit is already running.");
        if (!journal.healthy()) return say(source, "Prism edits are paused because an audit write failed.");
        Map<String, Plan> plans = restore ? restores : previews;
        String actor = actor(source);
        Plan plan = plans.get(actor);
        if (plan == null || plan.expires() < System.currentTimeMillis()) {
            plans.remove(actor);
            return say(source, restore ? "You have no rollback to restore." : "Run a fresh rollback preview first.");
        }
        if (source.getLevel() != plan.level()) return say(source, "Return to the dimension where the plan was created.");
        plans.remove(actor);
        job = new Job(source, plan, restore, includeClaims);
        return say(source, restore ? "Prism restore started." : "Prism rollback started.");
    }

    void tick() {
        if (job == null) return;
        List<AuditJournal.Entry> applied = new ArrayList<>();
        long now = System.currentTimeMillis();
        ServerLevel level = job.plan.level();
        long deadline = System.nanoTime() + 2_000_000L;
        for (int count = 0; count < 64 && job.index < job.plan.edits().size() && journal.healthy(); count++) {
            Edit edit = job.plan.edits().get(job.index++);
            apply(level, edit, now, applied);
            if (System.nanoTime() >= deadline) break;
        }
        journal.append(applied);
        if (job.index >= job.plan.edits().size() || !journal.healthy()) {
            int total = job.plan.edits().size();
            if (!job.inverse.isEmpty()) {
                restores.put(actor(job.source), new Plan(level, List.copyOf(job.inverse), Long.MAX_VALUE));
            }
            say(job.source, "Prism " + (job.restore ? "restore" : "rollback") + " changed " + job.changed
                + " blocks, skipped " + (total - job.changed) + " (" + job.claimed
                + " claimed or claim status unavailable).");
            job = null;
        }
    }

    private void apply(ServerLevel level, Edit edit, long now, List<AuditJournal.Entry> applied) {
        if (!level.hasChunkAt(edit.pos())) return;
        BlockState current = level.getBlockState(edit.pos());
        if (current.hasBlockEntity() || !encode(current).equals(edit.expected())) return;

        ClaimDetection.Result status = claims.at(level, edit.pos());
        if (!status.unknown().isEmpty() || !job.includeClaims && !status.claimed().isEmpty()) {
            job.claimed++;
            return;
        }
        BlockState replacement;
        try {
            replacement = BlockSnapshots.read(edit.replacement());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException invalid) {
            return;
        }
        if (replacement.hasBlockEntity() || !encode(replacement).equals(edit.replacement())) return;
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        if (!level.setBlock(edit.pos(), replacement, flags) || level.getBlockState(edit.pos()) != replacement) return;
        job.changed++;
        if (!job.restore) job.inverse.add(new Edit(edit.pos(), edit.replacement(), edit.expected()));
        applied.add(entry(now, job.source.getTextName(), actor(job.source), job.restore ? "RESTORE" : "ROLLBACK",
            level, edit.pos(), edit.expected(), edit.replacement(), status));
    }

    private static AuditJournal.Entry entry(long time, String player, String uuid, String kind,
            ServerLevel level, BlockPos pos, String before, String after, ClaimDetection.Result status) {
        return new AuditJournal.Entry(time, player, uuid, kind, dimension(level), pos.getX(), pos.getY(), pos.getZ(),
            before, after, status.describe());
    }

    private static String dimension(ServerLevel level) {
        return level.dimension().location().toString();
    }

    private static String encode(BlockState state) {
        return NbtUtils.writeBlockState(state).toString();
    }

    private static BlockPos position(CommandSourceStack source) {
        var pos = source.getPosition();
        return new BlockPos(Mth.floor(pos.x), Mth.floor(pos.y), Mth.floor(pos.z));
    }

    private static String actor(CommandSourceStack source) {
        return source.getEntity() == null ? "server:" + source.getTextName() : source.getEntity().getUUID().toString();
    }

    private int say(CommandSourceStack source, String message) {
        source.sendSystemMessage(Component.literal(message));
        return 1;
    }

    void close() {
        journal.close();
    }

    private record Edit(BlockPos pos, String expected, String replacement) {}
    private record Plan(ServerLevel level, List<Edit> edits, long expires) {}

    private static final class Job {
        final CommandSourceStack source;
        final Plan plan;
        final boolean restore;
        final boolean includeClaims;
        final List<Edit> inverse = new ArrayList<>();
        int index;
        int changed;
        int claimed;

        Job(CommandSourceStack source, Plan plan, boolean restore, boolean includeClaims) {
            this.source = source;
            this.plan = plan;
            this.restore = restore;
            this.includeClaims = includeClaims;
        }
    }
}
