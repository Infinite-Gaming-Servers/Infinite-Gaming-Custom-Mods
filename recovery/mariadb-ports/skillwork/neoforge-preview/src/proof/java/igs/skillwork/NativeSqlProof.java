// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("skillwork")
@PrefixGameTestTemplate(false)
public final class NativeSqlProof {
    static final UUID PLAYER = UUID.fromString("b30c4e86-6055-48d4-8ee8-29368a3d1bfd");

    @GameTest(template = "empty", batch = "zz_mariadb", timeoutTicks = 6000)
    public static void acceptedNativeMineReachesDatabase(GameTestHelper h) {
        if (!"1".equals(System.getenv("SK_NATIVE_SQL_FIXTURE"))) { h.succeed(); return; }
        if (!System.getenv("SK_FIXTURE_SCHEMA").startsWith("skillwork_fixture_")) throw new IllegalArgumentException();
        var mod = SkillworkNeo.loaded();
        var level = h.getLevel();
        var server = level.getServer();
        mod.begin(server, "127.0.0.1", Integer.parseInt(System.getenv("SK_FIXTURE_PORT")),
                System.getenv("SK_FIXTURE_SCHEMA"), Path.of(System.getenv("SK_FIXTURE_CA")),
                System.getenv("SK_FIXTURE_USER"), System.getenv("SK_FIXTURE_PASSWORD"),
                UUID.fromString(System.getenv("SK_FIXTURE_WORLD")));
        var result = new AtomicLong(-1);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(mod.readyFor(server), "MariaDB writer not ready"))
            .thenExecute(() -> {
                var profile = new GameProfile(PLAYER, "SkillworkFixture");
                var cookie = CommonListenerCookie.createInitial(profile, false);
                var connection = new Connection(PacketFlow.SERVERBOUND);
                new EmbeddedChannel(connection);
                var player = new ServerPlayer(server, level, profile, cookie.clientInformation());
                server.getPlayerList().placeNewPlayer(connection, player, cookie);
                player.setGameMode(GameType.SURVIVAL);
                var pos = h.absolutePos(new BlockPos(1, 1, 1));
                player.moveTo(pos.getX() + 0.5, pos.getY() + 2.0, pos.getZ() + 0.5, 0.0f, 0.0f);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                level.setBlockAndUpdate(pos, Blocks.COAL_ORE.defaultBlockState());
                h.assertTrue(player.gameMode.destroyBlock(pos), "Native Survival mine did not get accepted");
                var placed = pos.offset(1, 0, 0);
                PlacedMining.get(level).mark(placed);
                level.setBlockAndUpdate(placed, Blocks.COAL_ORE.defaultBlockState());
                h.assertTrue(player.gameMode.destroyBlock(placed), "Placed control block did not break");
                h.runAfterDelay(10, () -> h.assertTrue(mod.requestCommittedMining(player, result::set),
                        "Cannot request the same player's committed balance"));
            }).thenWaitUntil(() -> h.assertTrue(result.get() == 50, "Committed mining should be exactly 50"))
            .thenExecute(() -> {
                server.getPlayerList().saveAll();
                org.slf4j.LoggerFactory.getLogger(NativeSqlProof.class).info(
                        "SKILLWORK_NATIVE_SQL_PASS one native Survival oracle; placed control denied; SQL balance 50");
            }).thenSucceed();
    }
}
