package com.infinitegamingservers.progression;

import com.google.gson.Gson;


import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

record Configuration(Settings settings, RankTable ranks, Migrations migrations, Gui gui, Messages messages,
                     Integrations integrations) {
    private static final Gson JSON = new Gson();

    static Configuration load(Path path) throws IOException {
        Files.createDirectories(path);
        return new Configuration(read(path, "config", Settings.class), read(path, "ranks", RankTable.class),
                read(path, "migrations", Migrations.class), read(path, "gui", Gui.class),
                read(path, "messages", Messages.class), read(path, "integrations", Integrations.class));
    }

    private static <T> T read(Path path, String name, Class<T> type) throws IOException {
        String file = name + ".json";
        Path target = path.resolve(file);
        if (Files.notExists(target)) {
            try (var defaults = Configuration.class.getResourceAsStream("/defaults/" + file)) {
                Files.copy(Objects.requireNonNull(defaults), target);
            }
        }
        if (Files.size(target) > 2_000_000) throw new IOException("Oversized configuration: " + file);
        try (var reader = Files.newBufferedReader(target)) {
            return Objects.requireNonNull(JSON.fromJson(reader, type), file);
        } catch (RuntimeException error) {
            throw new IOException("Invalid configuration: " + file, error);
        }
    }

    record Settings(int schemaVersion, Boolean enabled, Boolean automatic, Boolean dryRun,
                    Boolean silentLogin, Integer intervalSeconds) {
        Settings {
            if (schemaVersion != 1 || enabled == null || automatic == null || dryRun == null
                    || silentLogin == null || intervalSeconds == null || intervalSeconds < 5 || intervalSeconds > 3600) {
                throw new IllegalArgumentException("Invalid progression settings");
            }
        }
    }

    record Migrations(int schemaVersion, Map<UUID, Long> additionalTicks) {
        Migrations {
            if (schemaVersion != 1 || additionalTicks == null
                    || additionalTicks.values().stream().anyMatch(ticks -> ticks == null || ticks < 0)) {
                throw new IllegalArgumentException("Invalid migration offsets");
            }
            additionalTicks = Map.copyOf(additionalTicks);
        }

        long qualifying(UUID id, int vanillaTicks) {
            long offset = additionalTicks.getOrDefault(id, 0L);
            return Math.max(vanillaTicks, 0) + Math.min(offset, Long.MAX_VALUE - Math.max(vanillaTicks, 0));
        }
    }

    record Gui(int schemaVersion, Boolean enabled, Integer refreshSeconds, PackSettings pack,
               Boolean assumeLocalPack) {
        Gui {
            if (schemaVersion != 1 || pack == null || enabled == null || refreshSeconds == null || refreshSeconds < 5 || refreshSeconds > 60) {
                throw new IllegalArgumentException("Invalid dashboard configuration");
            }
            assumeLocalPack = Boolean.TRUE.equals(assumeLocalPack);
        }
    }

    record Messages(int schemaVersion, Boolean broadcast, String promotion) {
        Messages {
            if (schemaVersion != 1 || broadcast == null || promotion == null || promotion.length() > 256) {
                throw new IllegalArgumentException("Invalid message configuration");
            }
        }
    }

    record Integrations(int schemaVersion, Boolean ftbChunks) {
        Integrations {
            if (schemaVersion != 1 || ftbChunks == null) throw new IllegalArgumentException("Invalid integration configuration");
        }
    }
}
