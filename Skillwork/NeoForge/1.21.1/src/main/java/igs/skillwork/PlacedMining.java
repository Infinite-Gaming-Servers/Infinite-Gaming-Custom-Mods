// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;

/** Tracks observed player/mod placements in this one level. At capacity it refuses all progress. */
final class PlacedMining extends SavedData {
    private static final int LIMIT = 250_000;
    private static final Factory<PlacedMining> FACTORY = new Factory<>(PlacedMining::new, PlacedMining::load,
            DataFixTypes.LEVEL);
    private final Set<Long> marked = new HashSet<>();
    private boolean saturated;

    static PlacedMining get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "skillwork_mining_placements");
    }

    private static PlacedMining load(CompoundTag tag, HolderLookup.Provider provider) {
        var result = new PlacedMining();
        long[] places = tag.getLongArray("positions");
        result.saturated = tag.getBoolean("saturated") || places.length > LIMIT;
        if (!result.saturated) for (long l : places) result.marked.add(l);
        return result;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("saturated", saturated);
        tag.putLongArray("positions", marked.stream().mapToLong(Long::longValue).toArray());
        return tag;
    }

    void mark(BlockPos pos) {
        if (!saturated && marked.add(pos.asLong())) {
            if (marked.size() >= LIMIT) { saturated = true; marked.clear(); }
            setDirty();
        }
    }

    boolean blocked(BlockPos pos) { return saturated || marked.contains(pos.asLong()); }
}
