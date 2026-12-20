package com.infinitecommunications.bridge.discord;

import com.infinitecommunications.bridge.compat.LuckPermsHook.Rank;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DiscordAuthorTest {
    private static final String RANK = "⚙ Developer |";

    @Test
    void providerRankIsSeparatedBeforeFormattingTheBotLine() {
        var rank = new Rank("<gradient:#AA0000:#FF5555>⚙ Developer</gradient> &7| ", "&6[VIP]");
        var author = new DiscordAuthor(rank.plainPrefix(), RANK + " Zoë [VIP]", rank.plainSuffix());
        assertEquals("Zoë", author.name());
        assertEquals("⚙ Developer | Zoë [VIP]", author.webhookName());
        assertEquals("Zoë says hello", author.botLine("{name} says {message}", "", "hello"));
        var plain = new DiscordAuthor(RANK, "Zoë", "[VIP]");
        String format = "{server} **{prefix}{name}{suffix}** » {message}";
        assertEquals(plain.botLine(format, "ATM10", "hello"), author.botLine(format, "ATM10", "hello"));
    }

    @Test
    void repeatedRanksAreCollapsedOnlyAtTheEdges() {
        String doubled = RANK + " " + RANK;
        assertEquals(RANK + " Zoë", new DiscordAuthor(RANK, doubled + " Zoë", "").webhookName());
        assertEquals(RANK + " Zoë", new DiscordAuthor(doubled, "Zoë", "").webhookName());
        assertEquals("Mod Modern", new DiscordAuthor("Mod", "Modern", "").webhookName());
        assertEquals("Mod Mod", new DiscordAuthor("Mod", "Mod", "").webhookName());
        assertEquals("Mod Mod_Name", new DiscordAuthor("Mod", "Mod_Name", "").webhookName());
        assertEquals("Mod Zoë Mod Team", new DiscordAuthor("Mod", "Zoë Mod Team", "").webhookName());
        assertEquals("[A] [B] Zoë", new DiscordAuthor("[A] [B]", "Zoë", "").webhookName());
        assertEquals("Zoë Zoë", new DiscordAuthor("", "Zoë Zoë", "").webhookName());
        assertEquals("SuperVIP VIP", new DiscordAuthor("", "SuperVIP", "VIP").webhookName());
    }
}
