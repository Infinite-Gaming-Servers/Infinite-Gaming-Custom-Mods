// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("skillwork")
@PrefixGameTestTemplate(false)
public final class NativeProof {
    @GameTest(template = "empty")
    public static void registersOffByDefault(GameTestHelper h) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var node = h.getLevel().getServer().getCommands().getDispatcher().getRoot().getChild("skillwork");
        h.assertTrue(node != null && node.getChild("status") != null && node.getChild("mining") != null,
                "Skillwork commands should register");
        int result = h.getLevel().getServer().getCommands().getDispatcher().execute(
                h.getLevel().getServer().getCommands().getDispatcher().parse("skillwork status",
                        h.getLevel().getServer().createCommandSourceStack()));
        if (!"1".equals(System.getenv("SK_NATIVE_SQL_FIXTURE")))
            h.assertTrue(result == 0, "Unconfigured SQL must not report ready");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void placementUsesNativeSavedData(GameTestHelper h) {
        var local = h.absolutePos(new BlockPos(0,1,0));
        var adjacent = local.offset(1,0,0);
        var data = PlacedMining.get(h.getLevel());
        h.assertTrue(!data.blocked(local), "Fresh fixture position unexpectedly tracked");
        data.mark(local);
        h.assertTrue(PlacedMining.get(h.getLevel()).blocked(local), "Native storage did not retain marked location");
        h.assertTrue(!data.blocked(adjacent), "Placement must not mark adjacent block");
        var serialized = data.save(new CompoundTag(), h.getLevel().registryAccess()).getLongArray("positions");
        boolean found = java.util.Arrays.stream(serialized).anyMatch(n -> n == local.asLong());
        h.assertTrue(found, "Placement missing from native saved-data serialization");
        h.succeed();
    }
}
