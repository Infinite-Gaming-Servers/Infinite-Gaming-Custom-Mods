package com.infinitegamingservers.progression;

import java.util.HashSet;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NicknameRanksTest {
    @Test
    void distinguishesAPlainNicknameFromAnExistingPrefix() {
        assertTrue(NicknameRanks.bareNickname(Component.literal("Magi").withStyle(style -> style.withColor(0xFF0000)), "Magi"));
        assertFalse(NicknameRanks.bareNickname(Component.literal("[Wanderer] Magi"), "Magi"));
        assertFalse(NicknameRanks.bareNickname(Component.literal("AccountName"), ""));
    }

    @Test
    void keepsGradientColorsAndTheNicknamesOwnStyle() {
        var nickname = Component.literal("Magi").withStyle(style -> style.withColor(0xFFFFFF));
        var result = NicknameRanks.prepend(nickname, "<gradient:#63D5E6:#B8EFF6>[Wanderer]</gradient>");
        assertEquals("[Wanderer] Magi", result.getString());
        var colors = new HashSet<Integer>();
        result.visit((style, part) -> {
            if (part.equals("Magi")) assertEquals(0xFFFFFF, style.getColor().getValue());
            else if (style.getColor() != null) colors.add(style.getColor().getValue());
            return Optional.empty();
        }, Style.EMPTY);
        assertTrue(colors.size() > 1);
    }

    @Test
    void readsLegacyPrefixesAndKeepsTheirExistingSpacing() {
        var nickname = Component.literal("Magi");
        var result = NicknameRanks.prepend(nickname, "&6[Wanderer]&r  ");
        assertEquals("[Wanderer]  Magi", result.getString());
        assertEquals(0xFFAA00, result.getSiblings().get(0).getSiblings().get(0).getStyle().getColor().getValue());
        assertSame(nickname, NicknameRanks.prepend(nickname, "&6"));
    }
}
