package com.infinitegamingservers.progression;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;

final class ChunkAllowances {
    static final Snapshot UNAVAILABLE = new Snapshot(-1, -1, -1, -1);
    private final boolean installed;
    private final OpenParties openParties = OpenParties.resolve();
    private Access access;
    private boolean attempted;
    private boolean warned;

    ChunkAllowances(boolean installed) { this.installed = installed; }

    boolean hasOpenParties() { return openParties != null; }

    Snapshot read(ServerPlayer player) {
        if (openParties != null) {
            try {
                return openParties.read(player);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
                if (!warned) LogUtils.getLogger().warn("Could not read Open Parties and Claims limits", error);
                warned = true;
                return UNAVAILABLE;
            }
        }
        try {
            Object data = team(player);
            if (data == null) return UNAVAILABLE;
            return new Snapshot((int) access.maxClaims().invoke(data), (int) access.maxForce().invoke(data),
                    ((Collection<?>) access.claimed().invoke(data)).size(),
                    ((Collection<?>) access.forced().invoke(data)).size());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            warn(error);
            return UNAVAILABLE;
        }
    }

    void refresh(ServerPlayer player) {
        try {
            Object data = team(player);
            if (data != null) access.checkForceLoading().invoke(data, player.getUUID());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            warn(error);
        }
    }

    private Object team(ServerPlayer player) throws ReflectiveOperationException {
        if (!attempted) {
            attempted = true;
            if (installed) access = Access.resolve();
        }
        if (access == null) return null;
        Object api = access.api().invoke(null);
        if (!(boolean) access.ready().invoke(api)) return null;
        return access.team().invoke(access.manager().invoke(api), player);
    }

    private void warn(Throwable error) {
        if (!warned) LogUtils.getLogger().warn("Could not read or refresh FTB Chunks team data", error);
        warned = true;
    }

    private record OpenParties(Method api, Method manager, Method claims, Method loads,
                               Method info, Method claimed, Method forced) {
        static OpenParties resolve() {
            try {
                var api = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI", false,
                        ChunkAllowances.class.getClassLoader());
                var manager = api.getMethod("getServerClaimsManager");
                var type = manager.getReturnType();
                var info = type.getMethod("getPlayerInfo", java.util.UUID.class);
                return new OpenParties(api.getMethod("get", net.minecraft.server.MinecraftServer.class), manager,
                        type.getMethod("getPlayerFullClaimLimit", ServerPlayer.class),
                        type.getMethod("getPlayerFullForceloadLimit", ServerPlayer.class), info,
                        info.getReturnType().getMethod("getClaimCount"),
                        info.getReturnType().getMethod("getForceloadCount"));
            } catch (ClassNotFoundException absent) {
                return null;
            } catch (ReflectiveOperationException | LinkageError error) {
                LogUtils.getLogger().warn("Unsupported Open Parties and Claims API", error);
                return null;
            }
        }

        Snapshot read(ServerPlayer player) throws ReflectiveOperationException {
            var serverApi = api.invoke(null, player.getServer());
            if (serverApi == null) return UNAVAILABLE;
            var service = manager.invoke(serverApi);
            if (service == null) return UNAVAILABLE;
            var owner = info.invoke(service, player.getUUID());
            return new Snapshot((int) claims.invoke(service, player), (int) loads.invoke(service, player),
                    owner == null ? 0 : (int) claimed.invoke(owner), owner == null ? 0 : (int) forced.invoke(owner));
        }
    }

    private record Access(Method api, Method ready, Method manager, Method team, Method maxClaims,
                          Method maxForce, Method claimed, Method forced, Method checkForceLoading) {
        static Access resolve() throws ReflectiveOperationException {
            String prefix = "dev.ftb.mods.ftbchunks.api.";
            var api = Class.forName(prefix + "FTBChunksAPI");
            var contract = Class.forName(prefix + "FTBChunksAPI$API");
            var manager = Class.forName(prefix + "ClaimedChunkManager");
            var data = Class.forName(prefix + "ChunkTeamData");
            return new Access(api.getMethod("api"), contract.getMethod("isManagerLoaded"), contract.getMethod("getManager"),
                    manager.getMethod("getOrCreateData", ServerPlayer.class), data.getMethod("getMaxClaimChunks"),
                    data.getMethod("getMaxForceLoadChunks"), data.getMethod("getClaimedChunks"),
                    data.getMethod("getForceLoadedChunks"), data.getMethod("checkMemberForceLoading", java.util.UUID.class));
        }
    }

    record Snapshot(int claims, int force, int claimed, int forced) {
        List<String> lines() {
            if (claims < 0 || force < 0) return List.of("Chunk limits unavailable");
            return List.of("Claims: " + claimed + " / " + claims + " (" + Math.max(0, claims - claimed) + " left)",
                    "Force loads: " + forced + " / " + force + " (" + Math.max(0, force - forced) + " left)");
        }
    }
}
