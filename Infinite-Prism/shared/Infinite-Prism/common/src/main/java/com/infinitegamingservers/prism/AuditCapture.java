package com.infinitegamingservers.prism;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

public final class AuditCapture {
    private static final ThreadLocal<Action> CURRENT = new ThreadLocal<>();

    public static <T> T playerAction(ServerPlayer player, Supplier<T> operation) {
        Prism prism = Prism.get(player.getServer());
        if (prism == null || !prism.server.isSameThread() || CURRENT.get() != null) return operation.get();
        Action action = new Action(player, new LinkedHashMap<>());
        CURRENT.set(action);
        try {
            return operation.get();
        } finally {
            CURRENT.remove();
            prism.audit.record(action);
        }
    }

    public static void beforeSet(ServerLevel level, BlockPos pos) {
        Action action = CURRENT.get();
        if (action == null || !level.hasChunkAt(pos)) return;
        Position key = new Position(level, pos.immutable());
        action.changes().computeIfAbsent(key, ignored -> level.getBlockState(pos));
    }

    record Position(ServerLevel level, BlockPos pos) {}
    record Action(ServerPlayer player, Map<Position, BlockState> changes) {}
}
