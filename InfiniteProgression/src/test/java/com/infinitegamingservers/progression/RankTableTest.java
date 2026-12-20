package com.infinitegamingservers.progression;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RankTableTest {
    @TempDir Path directory;
    private static final List<String> ID_ORDER = List.of("serf", "wanderer", "squire", "knight", "champion",
            "marshal", "lord", "viscount", "baron", "count", "duke", "archduke", "king",
            "high_king", "emperor", "eternal");
    private static final long[] HOURS = {0, 6, 24, 72, 168, 336, 504, 720, 1080, 1440, 1800,
            2160, 2520, 2880, 3600, 4320};

    @Test
    void matchesAllDefaultIdsAndThresholdBoundaries() throws Exception {
        var settings = Configuration.load(directory);
        var table = settings.ranks();
        assertEquals(ID_ORDER, table.ids());
        assertEquals("playtime", table.track());
        assertTrue(settings.settings().dryRun());
        for (int index = 0; index < HOURS.length; index++) {
            long ticks = HOURS[index] * RankTable.TICKS_PER_HOUR;
            assertEquals(ticks, table.ranks().get(index).ticks());
            assertEquals(Math.max(0, index - 1), table.eligible(ticks - 1));
            assertEquals(index, table.eligible(ticks));
            assertEquals(index, table.eligible(ticks + 1));
        }
        assertEquals(0, table.eligible(0));
        assertEquals(15, table.eligible(Integer.MAX_VALUE));
    }

    @Test
    void allowsDefaultOnlyAsAnImplicitStartingRank() throws Exception {
        var settings = Configuration.load(directory).ranks();
        assertEquals(ID_ORDER, settings.trackIds());
        assertNull(LuckPermsRanks.trackMismatch(settings, ID_ORDER));
        var texture = settings.ranks().get(0).texture();
        var trainer = new RankTable.Rank("default", "New Trainer", 0, texture);
        var scout = new RankTable.Rank("poke_scout", "Poké Scout", 6, texture);
        var catcher = new RankTable.Rank("bug_catcher", "Bug Catcher", 24, texture);
        var table = new RankTable(1, "playtime", List.of(trainer, scout, catcher), settings.protectedTracks());
        assertEquals(List.of("poke_scout", "bug_catcher"), table.trackIds());
        assertNull(LuckPermsRanks.trackMismatch(table, table.trackIds()));
        assertTrue(LuckPermsRanks.trackMismatch(table, table.ids()).contains("position 1"));
        assertTrue(LuckPermsRanks.trackMismatch(table, List.of("poke_scout")).contains("position 2"));
        assertEquals(0, table.eligible(6 * RankTable.TICKS_PER_HOUR - 1));
        assertEquals(1, table.eligible(6 * RankTable.TICKS_PER_HOUR));
        assertEquals(2, table.eligible(28 * RankTable.TICKS_PER_HOUR + 13 * 1200));
        assertThrows(IllegalArgumentException.class, () -> new RankTable(1, "playtime",
                List.of(trainer), settings.protectedTracks()));
        assertThrows(IllegalArgumentException.class, () -> new RankTable(1, "playtime",
                List.of(settings.ranks().get(0), new RankTable.Rank("default", "Default", 6, texture)),
                settings.protectedTracks()));
    }

    @Test
    void reportsSegmentProgressAndCompletion() throws Exception {
        var table = Configuration.load(directory).ranks();
        var duke = table.progress(10, 2040 * RankTable.TICKS_PER_HOUR);
        assertEquals(2.0 / 3, duke.fraction(), 1e-10);
        assertEquals(120 * RankTable.TICKS_PER_HOUR, duke.remaining());
        assertEquals(new RankTable.Progress(1, 0), table.progress(15, 0));
        assertEquals(new RankTable.Progress(1, 0), table.progress(10, Long.MAX_VALUE));
        assertEquals(0, table.progress(10, Long.MIN_VALUE).fraction());
    }

    @Test
    void rejectsInvalidRankTables() throws Exception {
        var table = Configuration.load(directory).ranks();
        var baseline = table.ranks().get(0);
        assertThrows(IllegalArgumentException.class, () -> new RankTable(1, "playtime",
                List.of(baseline, baseline), table.protectedTracks()));
        var protectedRank = new RankTable.Rank("admin", "Admin", 6, baseline.texture());
        assertThrows(IllegalArgumentException.class, () -> new RankTable(1, "playtime",
                List.of(baseline, protectedRank), table.protectedTracks()));
        var reversed = new java.util.ArrayList<>(table.ranks());
        java.util.Collections.reverse(reversed);
        assertThrows(IllegalArgumentException.class, () -> new RankTable(1, "playtime",
                reversed, table.protectedTracks()));
        assertThrows(IllegalArgumentException.class, () -> new RankTable(1, "playtime",
                table.ranks(), Set.of()));
        Files.writeString(directory.resolve("config.json"), "{\"schemaVersion\":1,\"intervalSeconds\":2}");
        assertThrows(java.io.IOException.class, () -> Configuration.load(directory));
    }

    @Test
    void appliesExplicitOffsetsWithSaturation() {
        var player = UUID.randomUUID();
        var other = UUID.randomUUID();
        var offset = new Configuration.Migrations(1, Map.of(player, 72000L));
        assertEquals(72000, offset.qualifying(player, -1));
        assertEquals(72010, offset.qualifying(player, 10));
        assertEquals(10, offset.qualifying(other, 10));
        assertEquals(Long.MAX_VALUE, new Configuration.Migrations(1, Map.of(player, Long.MAX_VALUE)).qualifying(player, 10));
        assertThrows(IllegalArgumentException.class, () -> new Configuration.Migrations(1, Map.of(player, -1L)));
    }

    @Test
    void validatesGraphicalPackDistribution() {
        var id = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () ->
                new PackSettings(id, "https://example.test/igs.zip", "", false, ""));
        assertThrows(IllegalArgumentException.class, () ->
                new PackSettings(id, "file:///igs.zip", "a".repeat(40), false, ""));
        assertDoesNotThrow(() -> new PackSettings(id, "https://example.test/igs.zip",
                "a".repeat(40), false, "IGS Resources"));
    }

    @Test
    void usesDigestForVanillaPackWithLegacyIdFallback() {
        var id = UUID.randomUUID();
        var other = UUID.randomUUID();
        String digest = "a".repeat(40);
        var pack = new PackSettings(id, "", digest, false, "");
        assertTrue(pack.matchesVanilla(other, digest.toUpperCase(java.util.Locale.ROOT)));
        assertFalse(pack.matchesVanilla(id, "b".repeat(40)));
        var legacy = new PackSettings(id, "", "", false, "");
        assertTrue(legacy.matchesVanilla(id, ""));
        assertFalse(legacy.matchesVanilla(other, ""));
        assertFalse(new Configuration.Gui(1, true, 10, legacy, null).assumeLocalPack());
        assertTrue(new Configuration.Gui(1, true, 10, legacy, true).assumeLocalPack());
    }
}
