package com.infinitecommunications.bridge.compat;

import com.infinitecommunications.bridge.compat.LuckPermsHook.Rank;
import java.util.HashSet;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PublicRankTest {
    private static final String FORMAT = "{prefix}<white>{player}</white>{suffix} » {message}";

    @Test
    void nicknameWithRankAndNoSuffixMatchesUndecoratedNickname() {
        var rank = new Rank("<gradient:#ff0000:#0000ff>⚙ Developer</gradient> &7| ", null);
        for (String nickname : new String[]{"Zoë", "⚙ Developer | Zoë", "⚙ Developer | ⚙ Developer | Zoë"}) {
            assertEquals("⚙ Developer | Zoë » ok", format(FORMAT, rank, nickname));
        }
    }

    @Test
    void rankedDisplayKeepsOneColoredRankAndRealMessageTarget() {
        var rank = new Rank("<gradient:#ff0000:#0000ff>⚙ Developer</gradient> &7| ", "&6[VIP]");
        var line = LuckPermsHook.render(FORMAT, rank, "RealPlayer", "⚙ Developer | Zoë [VIP]",
                Component.literal("Developer | [VIP]"));
        assertEquals("⚙ Developer | Zoë [VIP] » Developer | [VIP]", line.getString());
        var colors = new HashSet<Integer>();
        var targets = new HashSet<String>();
        line.visit((style, text) -> {
            if (style.getColor() != null) colors.add(style.getColor().getValue());
            if (style.getClickEvent() != null) targets.add(style.getClickEvent().getValue());
            return Optional.empty();
        }, Style.EMPTY);
        assertTrue(colors.contains(0xff0000) && colors.contains(0x0000ff));
        assertEquals(java.util.Set.of("/msg RealPlayer "), targets);
    }

    @Test
    void respectsBoundariesAndOverriddenFormats() {
        var rank = new Rank("Mod", "VIP");
        assertEquals("Mod ModernVIP VIP » ok", format(FORMAT, rank, "ModernVIP"));
        assertEquals("Mod Mod_Name VIP » ok", format(FORMAT, rank, "Mod_Name"));
        assertEquals("Mod Zoë VIP » ok", format(FORMAT, rank, "Zoë"));
        assertEquals("Mod Zoë VIP » ok", format(FORMAT, rank, "Mod Mod Zoë VIP VIP"));
        assertEquals("Mod Zoë VIP » ok", format("{name} » {message}", rank, "Mod Zoë VIP"));
        assertEquals("Mod Zoë VIP » ok", format(FORMAT, new Rank("Mod Mod", "VIP VIP"), "Zoë"));
    }

    private static String format(String template, Rank rank, String label) {
        return LuckPermsHook.render(template, rank, "RealPlayer", label, Component.literal("ok")).getString();
    }
}
