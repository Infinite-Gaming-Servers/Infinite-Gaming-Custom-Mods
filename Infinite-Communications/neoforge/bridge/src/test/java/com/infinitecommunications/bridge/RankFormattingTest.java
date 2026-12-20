package com.infinitecommunications.bridge;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.infinitecommunications.bridge.compat.LuckPermsHook.Rank;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RankFormattingTest {
    @Test
    void miniMessageGradientAndLegacySuffixKeepTheirColors() {
        Rank rank = new Rank("<gradient:#ff0000:#0000ff>AB</gradient>", "&#00ff00VIP");
        Component name = rank.decorate(Component.literal("Player"));
        Map<String, Integer> colors = new HashMap<>();
        name.visit((style, text) -> {
            if (style.getColor() != null) {
                colors.put(text, style.getColor().getValue());
            }
            return Optional.empty();
        }, Style.EMPTY);

        assertEquals("AB Player VIP", name.getString());
        assertEquals(Map.of("A", 0xff0000, "B", 0x0000ff, "VIP", 0x00ff00), colors);
        assertEquals("AB", rank.plainPrefix());
        assertEquals("VIP", rank.plainSuffix());
    }
    @Test
    void announcementPreservesPrefixGradientAndBold() {
        Component line = com.infinitecommunications.bridge.compat.LuckPermsHook.formatAnnouncement(
                "&6[Announcement] &f<gradient:#ff0000:#0000ff><bold>AB</bold></gradient> &aOK");
        assertEquals("[Announcement] AB OK", line.getString());
        Map<String, Integer> colors = new HashMap<>();
        line.visit((style, text) -> {
            if (style.isBold()) colors.put(text, style.getColor().getValue());
            return Optional.empty();
        }, Style.EMPTY);
        assertEquals(Map.of("A", 0xff0000, "B", 0x0000ff), colors);
    }

    @Test
    void announcementPlainTextForDiscord() {
        Component line = com.infinitecommunications.bridge.compat.LuckPermsHook.formatAnnouncement(
                "<rainbow>Welcome</rainbow> <#00ff00>everyone</#00ff00>!");
        assertEquals("Welcome everyone!", line.getString());
    }
}
