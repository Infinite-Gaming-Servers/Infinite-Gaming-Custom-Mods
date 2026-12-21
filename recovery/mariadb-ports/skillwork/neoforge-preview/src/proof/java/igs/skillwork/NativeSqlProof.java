// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Path;
import java.util.UUID;
import java.util.EnumMap;
import java.util.concurrent.atomic.AtomicLong;
import igs.skillwork.proofmixin.FishingHookProofAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.projectile.FishingHook;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("skillwork")
@PrefixGameTestTemplate(false)
public final class NativeSqlProof {
    static final UUID PLAYER = UUID.fromString("b30c4e86-6055-48d4-8ee8-29368a3d1bfd");

    @GameTest(template = "empty", batch = "zz_mariadb", timeoutTicks = 6000)
    public static void acceptedNativeGatheringReachesDatabase(GameTestHelper h) {
        if (!"1".equals(System.getenv("SK_NATIVE_SQL_FIXTURE"))) { h.succeed(); return; }
        if (!System.getenv("SK_FIXTURE_SCHEMA").startsWith("skillwork_fixture_")) throw new IllegalArgumentException();
        var mod = SkillworkNeo.loaded();
        var level = h.getLevel();
        var server = level.getServer();
        mod.begin(server, "127.0.0.1", Integer.parseInt(System.getenv("SK_FIXTURE_PORT")),
                System.getenv("SK_FIXTURE_SCHEMA"), Path.of(System.getenv("SK_FIXTURE_CA")),
                System.getenv("SK_FIXTURE_USER"), System.getenv("SK_FIXTURE_PASSWORD"),
                UUID.fromString(System.getenv("SK_FIXTURE_WORLD")));
        EnumMap<XpStore.Skill, AtomicLong> balances = new EnumMap<>(XpStore.Skill.class);
        for (XpStore.Skill skill : XpStore.Skill.values()) balances.put(skill, new AtomicLong(-1));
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
                level.setBlockAndUpdate(pos, Blocks.COAL_ORE.defaultBlockState());
                h.assertTrue(player.gameMode.destroyBlock(pos), "Same-position replay ore did not break");

                var wood = pos.offset(0,0,1);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
                level.setBlockAndUpdate(wood, Blocks.CHERRY_LOG.defaultBlockState());
                h.assertTrue(player.gameMode.destroyBlock(wood), "Native woodcutting control failed");
                var wrongAxe = wood.offset(1,0,0);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SHOVEL));
                level.setBlockAndUpdate(wrongAxe, Blocks.OAK_LOG.defaultBlockState());
                h.assertTrue(player.gameMode.destroyBlock(wrongAxe), "Wrong-tool vanilla block did not break");
                var soil = pos.offset(0,0,2);
                level.setBlockAndUpdate(soil, Blocks.ROOTED_DIRT.defaultBlockState());
                h.assertTrue(player.gameMode.destroyBlock(soil), "Native excavation control failed");

                var flower = pos.offset(0,0,-1);
                level.setBlockAndUpdate(flower.below(), Blocks.GRASS_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(flower, Blocks.ALLIUM.defaultBlockState());
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                h.assertTrue(player.gameMode.destroyBlock(flower), "Native herbalism control failed");

                var cancel = new AtomicBoolean();
                java.util.function.Consumer<ItemFishedEvent> listener = e -> {
                    if (e.getEntity() == player && cancel.get()) e.setCanceled(true);
                };
                NeoForge.EVENT_BUS.addListener(listener);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
                castFixtureFish(player, level);
                cancel.set(true);
                castFixtureFish(player, level);
                NeoForge.EVENT_BUS.unregister(listener);

                var zombie = new net.minecraft.world.entity.monster.Zombie(EntityType.ZOMBIE, level);
                zombie.moveTo(player.getX() + 1, player.getY(), player.getZ(), 0, 0);
                level.addFreshEntity(zombie);
                float health = zombie.getHealth();
                player.attack(zombie);
                h.assertTrue(zombie.getHealth() < health, "Vanilla combat control did not land");

                var piston = pos.offset(4,0,0);
                var pistonCargo = piston.east();
                var pistonDestination = pistonCargo.east();
                level.setBlockAndUpdate(pistonCargo, Blocks.OAK_LOG.defaultBlockState());
                level.setBlockAndUpdate(piston, Blocks.PISTON.defaultBlockState()
                        .setValue(DirectionalBlock.FACING, Direction.EAST));
                level.setBlockAndUpdate(piston.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                h.runAfterDelay(14, () -> {
                    h.assertTrue(level.getBlockState(pistonDestination).is(Blocks.OAK_LOG),
                            "Real piston move did not complete");
                    h.assertTrue(PlacedMining.get(level).blocked(pistonDestination), "Piston destination was not blocked");
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
                    h.assertTrue(player.gameMode.destroyBlock(pistonDestination), "Piston-transported control failed to break");

                    for (var balance : balances.entrySet())
                        h.assertTrue(mod.requestCommittedXp(player, balance.getKey(), balance.getValue()::set),
                                "Cannot request " + balance.getKey() + " committed balance");
                });
            }).thenWaitUntil(() -> {
                h.assertTrue(balances.get(XpStore.Skill.MINING).get() == 400, "Expected one coal reward after both controls");
                h.assertTrue(balances.get(XpStore.Skill.WOODCUTTING).get() == 105, "Expected one cherry reward");
                h.assertTrue(balances.get(XpStore.Skill.EXCAVATION).get() == 60, "Expected one rooted dirt reward");
                h.assertTrue(balances.get(XpStore.Skill.HERBALISM).get() == 300, "Expected one allium reward");
                h.assertTrue(balances.get(XpStore.Skill.FISHING).get() == 100, "Expected one accepted cod only");
            }).thenExecute(() -> {
                server.getPlayerList().saveAll();
                org.slf4j.LoggerFactory.getLogger(NativeSqlProof.class).info(
                        "SKILLWORK_GATHER_SQL_PASS native five skill amounts, placed+replay+wrong-tool+piston+fish-cancel+combat denied");
            }).thenSucceed();
    }

    private static void castFixtureFish(ServerPlayer player, net.minecraft.server.level.ServerLevel level) {
        var hook = new FishingHook(player, level, 0, 0);
        hook.setPos(player.getX() + 0.5, player.getY(), player.getZ());
        ((FishingHookProofAccessor) hook).skillworkFixtureSetNibble(20);
        hook.retrieve(player.getMainHandItem());
    }
}
