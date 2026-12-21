package com.infinitegamingservers.prism;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.logging.LogUtils;
import java.nio.file.Path;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

public final class Prism {
    public static final String ID = "infinite_prism";
    static final Logger LOG = LogUtils.getLogger();
    private static Prism instance;
    final MinecraftServer server;
    final PrismAudit audit;
    final boolean luckPermsLoaded;
    private final ClearLag cleanup;

    private Prism(MinecraftServer server, Path configDirectory, Predicate<String> installed) {
        this.server = server;
        this.luckPermsLoaded = installed.test("luckperms");
        this.audit = new PrismAudit(server, new ClaimDetection(installed),
            new AuditJournal(server.getWorldPath(LevelResource.ROOT).resolve("infinite-prism").resolve("journal")));
        this.cleanup = new ClearLag(server, configDirectory, installed.test("neoplushies"));
    }

    static Prism get(MinecraftServer server) {
        return instance != null && instance.server == server ? instance : null;
    }

    public static void start(MinecraftServer server, Path configDirectory, Predicate<String> installed) {
        if (!server.isDedicatedServer()) return;
        instance = new Prism(server, configDirectory, installed);
        instance.cleanup.reload(server.createCommandSourceStack());
    }

    public static boolean inspectWand(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.level.Level level,
            net.minecraft.world.item.ItemStack stack, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        Prism current = get(player.getServer());
        return current != null && current.audit.inspectWand(player, level, stack, hand, hit);
    }

    public static void tick() {
        if (instance != null) {
            instance.cleanup.tick();
            instance.audit.tick();
        }
    }

    public static void stop(MinecraftServer server) {
        Prism current = get(server);
        if (current != null) {
            instance = null;
            current.audit.close();
        }
    }

    public static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        PrismAudit.register(dispatcher);
        ClearLagCommands.register(dispatcher);
    }

    private static final class ClearLagCommands {
        static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
            dispatcher.register(net.minecraft.commands.Commands.literal("clearlag")
                .requires(PrismPermission.CLEARLAG::allows)
                .then(command("preview", (service, source) -> service.start(source, true)))
                .then(command("run", (service, source) -> service.start(source, false)))
                .then(command("cancel", ClearLag::cancel))
                .then(command("status", (service, source) -> service.say(source, service.status())))
                .then(command("reload", ClearLag::reload)));
        }

        private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> command(
                String name, java.util.function.ToIntBiFunction<ClearLag, CommandSourceStack> action) {
            return net.minecraft.commands.Commands.literal(name).executes(context -> {
                CommandSourceStack source = context.getSource();
                Prism current = get(source.getServer());
                return current == null ? 0 : action.applyAsInt(current.cleanup, source);
            });
        }
    }
}
