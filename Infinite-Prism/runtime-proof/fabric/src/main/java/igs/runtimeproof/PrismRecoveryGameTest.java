package igs.runtimeproof;

import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

public final class PrismRecoveryGameTest implements FabricGameTest {
    private static final String GOOD = "10101010-abcd-1234-abcd-101010101010";
    private static final String OTHER = "20202020-abcd-1234-abcd-202020202020";

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 1000)
    public void recoveredLookup(GameTestHelper helper) throws Exception {
        var loader = FabricLoader.getInstance();
        check("fabric loader recognized production Prism", loader.isModLoaded("infinite_prism"));
        var origin = loader.getModContainer("infinite_prism").orElseThrow().getOrigin().getPaths();
        check("one exact installed Prism archive", origin.size() == 1 && Files.isRegularFile(origin.getFirst()));
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(origin.getFirst())));
        check("installed Prism archive checksum", sha.equals(System.getProperty("prism.expectedJarSha256")));

        var level = helper.getLevel();
        var server = level.getServer();
        var at = helper.absolutePos(new BlockPos(2, 2, 2));
        var dispatcher = server.getCommands().getDispatcher();
        check("real server registered Prism", dispatcher.getRoot().getChild("prism") != null);
        check("real server still registered ClearLag", dispatcher.getRoot().getChild("clearlag") != null);
        var source = server.createCommandSourceStack().withLevel(level).withPosition(Vec3.atCenterOf(at));
        var basic = source.withPermission(2);
        var staff = source.withPermission(3);
        var admin = source.withPermission(4);
        String named = "prism lookup where p:" + GOOD + " a:break r:5 since:1m";
        check("authorized named grammar", valid(dispatcher, staff, named));
        check("lookup permission denied at level two", !valid(dispatcher, basic, named));
        check("legacy positional lookup retained", valid(dispatcher, staff, "prism lookup 5 60 Alice"));
        check("lookup privilege cannot preview rollback", !valid(dispatcher, staff, "prism rollback preview 5 60 Alice"));
        check("real rollback grammar retained for admin", valid(dispatcher, admin, "prism rollback preview 5 60 Alice"));
        check("named scope not accepted on rollback", !valid(dispatcher, admin, "prism rollback preview where p:Alice"));

        var journal = server.getWorldPath(LevelResource.ROOT).resolve("infinite-prism/journal");
        Files.createDirectories(journal);
        String world = level.dimension().location().toString();
        long now = System.currentTimeMillis();
        var rows = List.of(
            row(now, GOOD, "BREAK", world, at, "MATCHED_UUID_BREAK"),
            row(now, OTHER, "BREAK", world, at, "WRONG_ACTOR"),
            row(now, GOOD, "PLACE", world, at, "WRONG_ACTION"),
            row(now, GOOD, "BREAK", "fixture:other", at, "WRONG_WORLD"),
            row(now, GOOD, "BREAK", world, at.offset(15, 0, 0), "WRONG_RADIUS"),
            row(now - 180000L, GOOD, "BREAK", world, at, "OUTSIDE_TIME"));
        for (var r : rows) {
            var date = java.time.Instant.ofEpochMilli(r.get("time").getAsLong()).atZone(ZoneOffset.UTC).toLocalDate();
            Files.writeString(journal.resolve(date + ".jsonl"), r + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }

        // GameTestServer may not be considered a dedicated server by MC.
        Class<?> prism = Class.forName("com.infinitegamingservers.prism.Prism");
        var instance = prism.getDeclaredField("instance");
        instance.setAccessible(true);
        if (instance.get(null) == null) {
            var ctor = prism.getDeclaredConstructor(MinecraftServer.class, Path.class, Predicate.class);
            ctor.setAccessible(true);
            instance.set(null, ctor.newInstance(server, Files.createTempDirectory("prism-fabric-proof"), (Predicate<String>) loader::isModLoaded));
            System.out.println("PRISM_RUNTIME_INFO fixture initialized real service because GameTestServer is not dedicated");
        }
        var messages = new ArrayList<String>();
        var collector = new CommandSource() {
            public void sendSystemMessage(Component text) { messages.add(text.getString()); }
            public boolean acceptsSuccess() { return true; }
            public boolean acceptsFailure() { return true; }
            public boolean shouldInformAdmins() { return false; }
        };
        var captured = staff.withSource(collector);
        dispatcher.execute("prism lookup where a:break a:place", captured);
        check("duplicate selector refused at command execution", messages.stream().anyMatch(x -> x.contains("only be used once")));
        messages.clear();
        dispatcher.execute("prism lookup where r:129", captured);
        check("unsupported radius refused at command execution", messages.stream().anyMatch(x -> x.contains("between 1 and 128")));
        messages.clear();
        dispatcher.execute(named, captured);
        check("named lookup starts on actual command path", messages.stream().anyMatch(x -> x.contains("Searching Prism history")));
        helper.succeedWhen(() -> {
            helper.assertTrue(messages.stream().anyMatch(x -> x.contains("Prism found")), "waiting for asynchronous journal result");
            check("lookup returns exactly matching scoped row", messages.stream().anyMatch(x -> x.contains("Prism found 1 recent matching changes")));
            check("actual JSONL row reaches command reply", messages.stream().anyMatch(x -> x.contains("MATCHED_UUID_BREAK")));
            check("wrong actor action world radius and age excluded", messages.stream().noneMatch(x -> x.contains("WRONG_") || x.contains("OUTSIDE_TIME")));
            System.out.println("PRISM_RUNTIME_FIXTURE_DONE 17");
        });
    }

    private static boolean valid(CommandDispatcher<CommandSourceStack> d, CommandSourceStack s, String command) {
        var p = d.parse(command, s);
        return !p.getReader().canRead() && p.getExceptions().isEmpty() && p.getContext().getCommand() != null;
    }
    private static void check(String name, boolean ok) {
        if (!ok) throw new AssertionError(name);
        System.out.println("PRISM_RUNTIME_PASS " + name);
    }
    private static JsonObject row(long now, String uuid, String kind, String dim, BlockPos pos, String marker) {
        var r = new JsonObject();
        r.addProperty("time", now);
        r.addProperty("player", "Alice");
        r.addProperty("uuid", uuid);
        r.addProperty("kind", kind);
        r.addProperty("dimension", dim);
        r.addProperty("x", pos.getX());
        r.addProperty("y", pos.getY());
        r.addProperty("z", pos.getZ());
        r.addProperty("before", marker);
        r.addProperty("after", "air");
        r.addProperty("claims", "fixture");
        return r;
    }
}
