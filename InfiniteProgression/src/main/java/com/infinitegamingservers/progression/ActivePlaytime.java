package com.infinitegamingservers.progression;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class ActivePlaytime {
    private static final Gson JSON = new Gson();
    private final Path path;
    private final Map<UUID, Long> excluded;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final int idleTicks;
    private boolean dirty;

    ActivePlaytime(Path stats, int idleSeconds) throws IOException {
        path = stats.resolve("infinite-progression-afk.dat");
        idleTicks = idleSeconds * 20;
        if (Files.exists(path)) {
            try (var reader = Files.newBufferedReader(path)) {
                Map<UUID, Long> saved = JSON.fromJson(reader, new TypeToken<Map<UUID, Long>>() {}.getType());
                if (saved == null || saved.values().stream().anyMatch(ticks -> ticks == null || ticks < 0)) {
                    throw new IOException("Invalid AFK playtime checkpoint " + path);
                }
                excluded = new HashMap<>(saved);
            }
        } else {
            excluded = new HashMap<>();
        }
    }

    void tick(ServerPlayer player, int raw) {
        tick(player.getUUID(), player.getLastActionTime(), raw);
    }

    void tick(UUID id, long lastAction, int raw) {
        var session = sessions.get(id);
        if (session == null) {
            sessions.put(id, new Session(lastAction, raw));
            return;
        }
        if (lastAction != session.lastAction) {
            session.lastAction = lastAction;
            session.idle = 0;
        } else if (session.idle < idleTicks) {
            session.idle++;
        }
        if (session.idle >= idleTicks && raw > session.raw) {
            excluded.merge(id, (long) raw - session.raw, Long::sum);
            dirty = true;
        }
        session.raw = raw;
    }

    long qualifying(UUID player, long raw) {
        return Math.max(0, raw - excluded.getOrDefault(player, 0L));
    }

    void logout(UUID id) { sessions.remove(id); }

    Map<UUID, Long> exclusions() { return Map.copyOf(excluded); }

    void save() throws IOException {
        if (!dirty) return;
        Files.createDirectories(path.getParent());
        var temporary = Files.createTempFile(path.getParent(), "progression-afk-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary)) { JSON.toJson(excluded, writer); }
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            dirty = false;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static final class Session {
        long lastAction;
        int raw;
        int idle;

        Session(long lastAction, int raw) {
            this.lastAction = lastAction;
            this.raw = raw;
        }
    }
}
