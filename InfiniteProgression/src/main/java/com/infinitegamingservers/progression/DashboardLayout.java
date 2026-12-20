package com.infinitegamingservers.progression;

import java.util.Arrays;
import java.util.stream.IntStream;

/** Shared logical coordinates for the artwork, bitmap fonts and vanilla menu slots. */
public final class DashboardLayout {
    public static final int WIDTH = 184, HEIGHT = 126, TOP_BLEED = 6;
    public static final int MARGIN = 12, PAD = 8, GAP = 8, RIGHT = WIDTH - MARGIN - PAD;
    public static final int TILE_COLUMNS = 4, TILE_ROWS = 3;
    public static final int TILE_WIDTH = WIDTH / TILE_COLUMNS, TILE_HEIGHT = (HEIGHT + TOP_BLEED) / TILE_ROWS;
    public static final int SLOT_COLUMNS = 9, SLOT_PITCH = 18;
    public static final int VANILLA_WIDTH = 176;
    // The panel and the fixed vanilla slot grid have the same center.
    public static final int SLOT_X = (WIDTH - VANILLA_WIDTH) / 2 + 8, SLOT_Y = 17;
    public static final int TITLE_X = SLOT_X, RANKS_PER_PAGE = 4;
    public static final int REFRESH_COLUMN = SLOT_COLUMNS - 1;
    public static final int PREVIOUS_COLUMN = 6, NEXT_COLUMN = 7;
    public static final int CLAIM_ROW = 94, FORCE_ROW = 102;
    public static final int BAR_Y = 78, BAR_HEIGHT = 6, BAR_SLICE = 8;
    public static final int FOOTER_BASELINE = 118;
    public static final int INVENTORY_LABEL_Y = 128;

    public static final int BACKGROUND = 0x0D131B, PANEL = 0x151E29, ELEVATED = 0x1A2532;
    public static final int BORDER = 0x2B3948, ACCENT = 0x63D5E6, TEXT = 0xF1F5F9;
    public static final int SECONDARY = 0x9CAFC1, MUTED = 0x64748B, POSITIVE = 0x70DFA0;
    public static final int MILESTONE = 0xF0C47A, LOCKED = 0x465362, ERROR = 0xEF6464;

    public static final Rect BODY = new Rect(MARGIN, 53, WIDTH - 2 * MARGIN, 52);
    public static final Rect FULL_BODY = new Rect(BODY.x(), BODY.y(), BODY.w(), 70);
    public static final Rect CURRENT = new Rect(BODY.x(), BODY.y(), (BODY.w() - GAP) / 2, BODY.h());
    public static final Rect UPCOMING = new Rect(CURRENT.right() + GAP, BODY.y(), CURRENT.w(), BODY.h());
    public static final Rect FOOTER = slots(5, 0, SLOT_COLUMNS);
    public static final Rect BAR = new Rect(MARGIN + PAD, BAR_Y, BODY.w() - 2 * PAD, BAR_HEIGHT);

    public record Rect(int x, int y, int w, int h) {
        public int right() { return x + w; }
        public int bottom() { return y + h; }
        public int centerX() { return x + w / 2; }
        public Rect withHeight(int height) { return new Rect(x, y, w, height); }
    }

    public enum Page { OVERVIEW, JOURNEY, BENEFITS, DETAILS, COMPLETE, PROGRESS, TEAM_USAGE }

    enum View {
        OVERVIEW(Page.OVERVIEW), JOURNEY(Page.JOURNEY), BENEFITS(Page.BENEFITS), DETAILS(Page.DETAILS),
        PROGRESS(Page.PROGRESS), TEAM_USAGE(Page.TEAM_USAGE);

        final Page page;

        View(Page page) { this.page = page; }

        int lastSelection(int rankCount) {
            return switch (this) {
                case JOURNEY -> pageCount(rankCount) - 1;
                case DETAILS -> rankCount - 1;
                default -> 0;
            };
        }
    }

    public enum TextSize {
        SMALL(9, 7.5f), MEDIUM(11, 9.5f), LARGE(14, 13f);

        public final int height;
        public final float points;

        TextSize(int height, float points) {
            this.height = height;
            this.points = points;
        }

        public int glyph(int baseline) {
            return 0xF0000 + (baseline * values().length + ordinal()) * 96;
        }
    }

    public enum Art {
        CARD(62, 22), ROW_1(54, 14), ROW_2(72, 14), ROW_3(90, 14), ROW_4(108, 14),
        DETAILS(57, 42), TROPHY(55, 38);

        public final int y, size;

        Art(int y, int size) {
            this.y = y;
            this.size = size;
        }

        public int glyph(int index) { return 0x100000 + ordinal() * 128 + index; }
        public int halo() { return 0xE450 + ordinal(); }
    }

    public static Rect slots(int row, int column, int span) {
        return new Rect(SLOT_X + column * SLOT_PITCH, SLOT_Y + row * SLOT_PITCH, span * SLOT_PITCH - 2, 16);
    }

    public static int slot(int row, int column) { return row * SLOT_COLUMNS + column; }

    public static boolean columnInside(int column, Rect panel) {
        Rect hit = slots(0, column, 1);
        return hit.x() >= panel.x() && hit.right() <= panel.right();
    }

    public static Rect tab(int index) { return slots(1, index * 2, 2); }

    public static Rect refreshButton() { return slots(0, REFRESH_COLUMN, 1); }

    public static int headerRight() { return refreshButton().right(); }

    public static Rect statPanel(int column, int y, int height) {
        int width = (FULL_BODY.w() - 3 * PAD) / 2;
        return new Rect(FULL_BODY.x() + PAD + column * (width + PAD), y, width, height);
    }

    public static int statTextX(int column) { return statPanel(column, 0, 0).x() + 5; }

    public static int statTextWidth() { return statPanel(0, 0, 0).w() - 10; }

    public static Rect rankRow(int index) { return slots(index + 2, 0, SLOT_COLUMNS); }

    public static int rankBaseline(int index) { return rankRow(index).y() + 11; }

    public static int pageCount(int ranks) { return ranks / RANKS_PER_PAGE + (ranks % RANKS_PER_PAGE > 0 ? 1 : 0); }

    public static double viewFraction(double fraction) {
        return Double.isNaN(fraction) ? 0 : Math.max(0, Math.min(fraction, 1));
    }

    public static int fillPixels(double fraction) { return (int) Math.floor((BAR.w() - 2) * viewFraction(fraction)); }

    public static int backdrop(Page page, int tile) {
        return tile == 0 ? 0xE000 + page.ordinal() : 0xE020 + page.ordinal() * 16 + tile - 1;
    }

    public static int rowTile(int row, boolean current, int tile) {
        return 0xE600 + row * 4 + (current ? 2 : 0) + tile;
    }

    public static int pager(boolean next, boolean enabled) {
        return 0xE570 + (next ? 2 : 0) + (enabled ? 1 : 0);
    }

    public static int[] baselines(TextSize size) {
        int[] rows = switch (size) {
            case SMALL -> new int[]{9, 73, 74, 77, 82, 83, 88, 93, 94, 99, 101, 102, 106, 113, 118, 119};
            case MEDIUM -> new int[]{73, 74, 83, 88, 94, 97, 99, 101, 102, 103, 110, 113, 117, 118};
            case LARGE -> new int[]{65};
        };
        return size == TextSize.SMALL
                ? IntStream.concat(Arrays.stream(rows), IntStream.range(0, RANKS_PER_PAGE).map(DashboardLayout::rankBaseline)).distinct().toArray()
                : rows;
    }

    private DashboardLayout() {}
}
