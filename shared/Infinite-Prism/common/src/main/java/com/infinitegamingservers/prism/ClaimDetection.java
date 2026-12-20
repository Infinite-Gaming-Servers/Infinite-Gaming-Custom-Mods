package com.infinitegamingservers.prism;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

final class ClaimDetection {
    private final List<Provider> active = new ArrayList<>();

    ClaimDetection(Predicate<String> installed) {
        register(installed, "minecolonies", ClaimDetection::mineColonies);
        register(installed, "openpartiesandclaims", ClaimDetection::openParties);
        register(installed, "flan", ClaimDetection::flan);
        register(installed, "ftbchunks", ClaimDetection::ftbChunks);
    }

    private void register(Predicate<String> installed, String id, Connector connector) {
        if (installed.test(id)) active.add(new Provider(id, connector));
    }

    Result at(ServerLevel level, BlockPos pos) {
        List<String> claimed = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        for (Provider provider : active) {
            try {
                if (provider.test(level, pos)) claimed.add(provider.id);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                if (!provider.warned) {
                    Prism.LOG.warn("Prism could not query claim provider {}", provider.id, error);
                    provider.warned = true;
                }
                unknown.add(provider.id);
            }
        }
        return new Result(List.copyOf(claimed), List.copyOf(unknown));
    }

    private static Lookup mineColonies() throws ReflectiveOperationException {
        Class<?> type = load("com.minecolonies.api.colony.IColonyManager");
        var getter = type.getMethod("getInstance");
        var claim = type.getMethod("getColonyByPosFromWorld", Level.class, BlockPos.class);
        return (level, pos) -> claim.invoke(getter.invoke(null), level, pos) != null;
    }

    private static Lookup openParties() throws ReflectiveOperationException {
        Class<?> type = load("xaero.pac.common.server.api.OpenPACServerAPI");
        var getter = type.getMethod("get", MinecraftServer.class);
        var manager = type.getMethod("getServerClaimsManager");
        var claim = manager.getReturnType().getMethod("get", ResourceLocation.class, int.class, int.class);
        return (level, pos) -> claim.invoke(manager.invoke(getter.invoke(null, level.getServer())),
            level.dimension().location(), pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    private static Lookup flan() throws ReflectiveOperationException {
        Class<?> type = load("io.github.flemmli97.flan.claim.ClaimStorage");
        var storage = type.getMethod("get", ServerLevel.class);
        var claim = type.getMethod("getClaimAt", BlockPos.class);
        return (level, pos) -> claim.invoke(storage.invoke(null, level), pos) != null;
    }

    private static Lookup ftbChunks() throws ReflectiveOperationException {
        Class<?> coords = load("dev.ftb.mods.ftblibrary.math.ChunkDimPos");
        var constructor = coords.getConstructor(Level.class, BlockPos.class);
        Class<?> api = load("dev.ftb.mods.ftbchunks.api.FTBChunksAPI");
        java.lang.reflect.Method accessor;
        try {
            accessor = api.getMethod("api");
        } catch (NoSuchMethodException legacyVersion) {
            var manager = api.getMethod("getManager");
            var claim = manager.getReturnType().getMethod("getChunk", coords);
            return (level, pos) -> claim.invoke(manager.invoke(null), constructor.newInstance(level, pos)) != null;
        }
        var getApi = accessor;
        var manager = getApi.getReturnType().getMethod("getManager");
        var claim = manager.getReturnType().getMethod("getChunk", coords);
        return (level, pos) -> claim.invoke(manager.invoke(getApi.invoke(null)), constructor.newInstance(level, pos)) != null;
    }

    private static Class<?> load(String name) throws ClassNotFoundException {
        return Class.forName(name, false, ClaimDetection.class.getClassLoader());
    }

    record Result(List<String> claimed, List<String> unknown) {
        String describe() {
            String current = claimed.isEmpty() ? "no claim detected" : String.join(", ", claimed);
            return unknown.isEmpty() ? current : current + " (unavailable: " + String.join(", ", unknown) + ")";
        }
    }

    @FunctionalInterface
    private interface Lookup {
        boolean test(ServerLevel level, BlockPos pos) throws ReflectiveOperationException;
    }

    @FunctionalInterface
    private interface Connector {
        Lookup connect() throws ReflectiveOperationException;
    }

    private static final class Provider {
        final String id;
        final Connector connector;
        Lookup lookup;
        boolean warned;

        Provider(String id, Connector connector) {
            this.id = id;
            this.connector = connector;
        }

        boolean test(ServerLevel level, BlockPos pos) throws ReflectiveOperationException {
            if (lookup == null) lookup = connector.connect();
            return lookup.test(level, pos);
        }
    }
}
