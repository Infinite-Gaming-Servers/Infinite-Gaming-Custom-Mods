package com.infinitegamingservers.progression;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;

import static com.infinitegamingservers.progression.DashboardLayout.*;
import static org.junit.jupiter.api.Assertions.*;

class DashboardLayoutTest {
    @Test
    void controlsAndArtworkShareTheSlotGrid() {
        assertEquals(WIDTH, TILE_COLUMNS * TILE_WIDTH);
        assertEquals(HEIGHT + TOP_BLEED, TILE_ROWS * TILE_HEIGHT);
        assertEquals(tab(0).w(), tab(2).w());
        assertEquals(SLOT_PITCH - 16, tab(1).x() - tab(0).right());
        assertEquals(SLOT_COLUMNS - 1, slot(0, REFRESH_COLUMN));
        assertEquals(16, refreshButton().w());
        assertEquals(slots(0, 0, SLOT_COLUMNS).right(), refreshButton().right());
        assertEquals(slots(0, REFRESH_COLUMN, 1).right(), headerRight());
        assertEquals(UPCOMING.right(), refreshButton().right());
        assertEquals(FULL_BODY.right(), refreshButton().right());
        assertEquals(FOOTER.right(), refreshButton().right());
        assertEquals((WIDTH - VANILLA_WIDTH) / 2 + 8, TITLE_X);
        assertEquals(WIDTH, BODY.right() + BODY.x());
        assertTrue(columnInside(0, CURRENT));
        assertTrue(columnInside(3, CURRENT));
        assertFalse(columnInside(4, CURRENT));
        assertFalse(columnInside(4, UPCOMING));
        assertTrue(columnInside(REFRESH_COLUMN, UPCOMING));
        assertEquals(CURRENT.w(), UPCOMING.w());
        assertEquals(GAP, UPCOMING.x() - CURRENT.right());
        assertEquals(1, pageCount(1));
        assertEquals(2, pageCount(5));
        assertEquals(32, pageCount(128));
        assertTrue(rankRow(RANKS_PER_PAGE - 1).bottom() <= HEIGHT);
    }

    @Test
    void dashboardEndsBeforeTheVanillaInventory() {
        assertTrue(HEIGHT < INVENTORY_LABEL_Y);
        assertTrue(BODY.bottom() <= HEIGHT);
        assertTrue(FULL_BODY.bottom() <= HEIGHT);
        assertTrue(FOOTER.bottom() <= HEIGHT);
        for (Art art : Art.values()) {
            assertTrue(art.y + art.size <= HEIGHT);
        }
        for (TextSize size : TextSize.values()) {
            for (int baseline : baselines(size)) {
                assertTrue(baseline + 5 <= HEIGHT, "descender at " + baseline);
            }
        }
    }

    @Test
    void clampsProgressWithoutAnArtificialMinimumFill() {
        assertEquals(0, fillPixels(Double.NaN));
        assertEquals(0, fillPixels(0));
        assertEquals(0, fillPixels(0.0001));
        assertEquals((BAR.w() - 2) / 2, fillPixels(0.5));
        assertEquals(BAR.w() - 2, fillPixels(1));
        assertEquals(BAR.w() - 2, fillPixels(12));
    }

    @Test
    void thePackRegistersEverySharedCanvasAndTextRow() throws IOException {
        var glyphs = new HashSet<Integer>();
        String index = Files.readString(Path.of(System.getProperty("dashboard.font")));
        for (var raw : JsonParser.parseString(index).getAsJsonObject().getAsJsonArray("providers")) {
            var provider = raw.getAsJsonObject();
            if (provider.has("chars")) {
                provider.getAsJsonArray("chars").forEach(row -> row.getAsString().codePoints().forEach(glyphs::add));
            } else {
                provider.getAsJsonObject("advances").keySet().forEach(row -> row.codePoints().forEach(glyphs::add));
            }
        }
        for (Page page : Page.values()) {
            for (int tile = 0; tile < TILE_COLUMNS * TILE_ROWS; tile++) {
                assertTrue(glyphs.contains(backdrop(page, tile)));
            }
        }
        for (TextSize size : TextSize.values()) {
            for (int baseline : baselines(size)) {
                for (int ch = 0; ch < 96; ch++) {
                    assertTrue(glyphs.contains(size.glyph(baseline) + ch));
                }
            }
        }
    }
}
