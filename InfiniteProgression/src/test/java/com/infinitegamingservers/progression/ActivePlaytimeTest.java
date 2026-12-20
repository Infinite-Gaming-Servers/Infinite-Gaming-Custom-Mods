package com.infinitegamingservers.progression;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ActivePlaytimeTest {
    @TempDir Path stats;

    @Test
    void excludesIdleTicksAndKeepsHistoryAcrossRestart() throws Exception {
        var id = UUID.randomUUID();
        var clock = new ActivePlaytime(stats, 5);
        for (int tick = 0; tick <= 110; tick++) {
            clock.tick(id, 0, 72000 + tick);
        }
        assertEquals(72099, clock.qualifying(id, 72110));
        clock.tick(id, 1, 72111);
        assertEquals(72100, clock.qualifying(id, 72111));
        clock.save();
        assertEquals(72100, new ActivePlaytime(stats, 5).qualifying(id, 72111));
    }

    @Test
    void interactionResetsIdleAndLogoutDropsSessionState() throws Exception {
        var id = UUID.randomUUID();
        var clock = new ActivePlaytime(stats, 5);
        for (int tick = 0; tick <= 200; tick++) {
            clock.tick(id, tick / 30, tick);
        }
        assertEquals(200, clock.qualifying(id, 200));
        clock.logout(id);
        clock.tick(id, 0, 200);
        assertEquals(200, clock.qualifying(id, 200));
    }
}
