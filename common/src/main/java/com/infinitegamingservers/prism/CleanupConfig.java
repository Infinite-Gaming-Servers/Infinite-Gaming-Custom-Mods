package com.infinitegamingservers.prism;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

record CleanupConfig(boolean automatic, int interval, int warning, boolean clearItems, int itemAge,
                     boolean clearCustomItemDrops, boolean clearMobs, int mobAge, boolean clearWildPokemon,
                     boolean allowPokemonCleanupWithNeoPlushies, Set<String> mobTypes, Set<String> excludedMobs,
                     Set<String> excludedItems, Set<String> excludedDimensions) {
    private static final String DEFAULTS = """
        # Automatic cleanup is opt-in. The preview and run commands work independently.
        automatic=false
        intervalSeconds=300
        warningSeconds=30
        clearItems=true
        minimumItemAgeSeconds=120
        clearCustomItemDrops=false
        clearMobs=false
        minimumMobAgeSeconds=120
        clearWildPokemon=false
        # NeoPlushies can represent decorations as Pokémon. Keep them all unless explicitly opted in.
        allowPokemonCleanupWithNeoPlushies=false
        # Full registry IDs or namespace:* entries. Keep this list narrow on modpacks.
        mobTypes=minecraft:zombie,minecraft:skeleton,minecraft:spider,minecraft:creeper
        excludedMobTypes=neoplushies:*,tensura:*
        excludedItemTypes=neoplushies:*,cobbleverse_plushie_gacha:*,cobblemon:*,tensura:*
        excludedDimensions=
        """;

    static CleanupConfig read(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        if (Files.notExists(file)) Files.writeString(file, DEFAULTS);
        Properties settings = new Properties();
        try (Reader defaults = new java.io.StringReader(DEFAULTS)) {
            settings.load(defaults);
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            settings.load(reader);
        }
        int interval = seconds(settings, "intervalSeconds", 10, 86400);
        return new CleanupConfig(flag(settings, "automatic"), interval,
            seconds(settings, "warningSeconds", 0, interval / 20 - 1),
            flag(settings, "clearItems"), seconds(settings, "minimumItemAgeSeconds", 0, 86400),
            flag(settings, "clearCustomItemDrops"), flag(settings, "clearMobs"),
            seconds(settings, "minimumMobAgeSeconds", 0, 86400), flag(settings, "clearWildPokemon"),
            flag(settings, "allowPokemonCleanupWithNeoPlushies"),
            ids(settings, "mobTypes"), ids(settings, "excludedMobTypes"),
            ids(settings, "excludedItemTypes"), ids(settings, "excludedDimensions"));
    }

    private static boolean flag(Properties settings, String key) {
        return switch (settings.getProperty(key).strip()) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException(key + " must be true or false");
        };
    }

    private static int seconds(Properties settings, String key, int minimum, int maximum) {
        try {
            int value = Integer.parseInt(settings.getProperty(key).strip());
            if (value >= minimum && value <= maximum) return value * 20;
        } catch (NumberFormatException ignored) {
            // Report the bounds alongside the invalid setting.
        }
        throw new IllegalArgumentException(key + " must be between " + minimum + " and " + maximum);
    }

    private static Set<String> ids(Properties settings, String key) {
        return Arrays.stream(settings.getProperty(key).split(","))
            .map(String::strip).filter(id -> !id.isEmpty()).map(id -> {
                if (!id.matches("(?:[a-z0-9_.-]+):(?:[a-z0-9_./-]+|\\*)")) {
                    throw new IllegalArgumentException("Invalid registry ID in " + key + ": " + id);
                }
                return id;
            }).collect(Collectors.toUnmodifiableSet());
    }

    static boolean matches(Set<String> entries, String id) {
        return entries.contains(id) || entries.contains(id.substring(0, id.indexOf(':') + 1) + "*");
    }
}
