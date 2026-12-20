package com.infinitegamingservers.progression;

final class RankHomeLayout {
    // Minecraft 1.21.1 draws the parchment at y=2 and starts book text at (36, 32).
    static final int BOOK_TEXT_X = 36, BOOK_TEXT_Y = 32;
    static final int FRAME_X = 20, FRAME_Y = 3, FRAME_WIDTH = 146, FRAME_HEIGHT = 180;
    static final int FRAME_LEFT_WIDTH = BOOK_TEXT_X - FRAME_X;
    static final int INSET = 6, CONTENT_WIDTH = 100;
    static final int TAB_Y = 48;
    static final int HOME_WIDTH = 29, RANKS_WIDTH = 30, BENEFITS_WIDTH = 41, TAB_GAP = 4;
    static final int REFRESH_WIDTH = 42;
    static final int CARD_GAP = 4, CARD_WIDTH = (CONTENT_WIDTH - CARD_GAP) / 2;
    static final int ART_WIDTH = 18;
    static final int PREVIOUS_X = 43, NEXT_X = 116, ARROW_Y = 159, ARROW_WIDTH = 23, ARROW_HEIGHT = 13;
    static final int PREVIOUS_GLYPH = 0xE030, NEXT_GLYPH = 0xE032;
    static final int FRAME_LEFT_GLYPH = 0xE020;
    static final int ART_GLYPH = 0xE800;

    enum Surface {
        HOME(0), RANKS(1), BENEFITS(2), OVERVIEW(0), UNAVAILABLE(-1);

        final int selectedTab;

        Surface(int selectedTab) { this.selectedTab = selectedTab; }

        int rightGlyph() { return 0xE000 + ordinal(); }
    }
}
