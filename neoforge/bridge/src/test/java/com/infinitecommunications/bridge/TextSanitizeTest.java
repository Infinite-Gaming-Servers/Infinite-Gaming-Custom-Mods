package com.infinitecommunications.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.infinitecommunications.bridge.util.Durations;
import com.infinitecommunications.bridge.util.Text;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Nettoyage des textes echanges entre Minecraft et Discord. */
class TextSanitizeTest {

    @Test
    @DisplayName("Le pseudo reel se retrouve derriere le grade du nom d'affichage")
    void playerNameBehindRank() {
        var online = java.util.List.of("vyrriox", "Leirbag22", "Dev", "Dev2");
        assertEquals("vyrriox", Text.playerName("[Owner]  vyrriox", online));
        assertEquals("Dev2", Text.playerName("[P] Dev2", online), "le plus long, pas Dev");
        assertEquals("Dev", Text.playerName("Dev", online));
        assertEquals("Dev", Text.playerName("\u00a76[Admin] \u00a7fDev", online), "codes couleur retires");
        assertEquals("Absent", Text.playerName("[Helper] Absent", online), "hors ligne : dernier mot");
        assertEquals("Server", Text.playerName("Server", online));
        assertEquals("[Rcon]", Text.playerName("[Rcon]", online), "pas un pseudo : garde tel quel");
    }

    @Test
    @DisplayName("Un joueur ne peut pas afficher une mention de masse sur Discord")
    void massMentionsAreNeutralized() {
        assertFalse(Text.forDiscord("salut @everyone").contains("@everyone"));
        assertFalse(Text.forDiscord("salut @here").contains("@here"));
        // Le texte reste lisible : seule une espace de largeur nulle est inseree apres le @.
        assertTrue(Text.forDiscord("salut @everyone").contains("everyone"));
    }

    @Test
    @DisplayName("Les mentions de role et de membre sont desamorcees")
    void idMentionsAreNeutralized() {
        assertFalse(Text.forDiscord("coucou <@&123456789012345678>").contains("<@&123456789012345678>"));
        assertFalse(Text.forDiscord("coucou <@123456789012345678>").contains("<@123456789012345678>"));
    }

    @Test
    @DisplayName("Une adresse e-mail n'est pas abimee")
    void plainAtSignIsKept() {
        assertEquals("contact@infinite.fr", Text.forDiscord("contact@infinite.fr"));
    }

    @Test
    @DisplayName("Le markdown Discord est echappe")
    void markdownIsEscaped() {
        String out = Text.forDiscord("**gras** et `code`");
        assertFalse(out.contains("**gras**"));
        assertFalse(out.contains("`code`"));
    }

    @Test
    @DisplayName("Les codes couleur Minecraft disparaissent dans les deux sens")
    void formattingCodesAreStripped() {
        assertEquals("rouge", Text.forDiscord("§crouge"));
        assertEquals("rouge", Text.forDiscord("&crouge"));
        assertEquals("texte", Text.forMinecraft("§ktexte", 100));
        assertFalse(Text.forMinecraft("&4&ladmin", 100).contains("&4"));
    }

    @Test
    @DisplayName("Un message Discord trop long est coupe et tient sur une ligne")
    void longMessagesAreTruncated() {
        String out = Text.forMinecraft("a".repeat(500) + "\nsuite", 64);
        assertEquals(64, out.length());
        assertFalse(out.contains("\n"));
    }

    @Test
    @DisplayName("Les durees sont analysees et formatees")
    void durationsRoundTrip() {
        assertEquals(30 * 60_000L, Durations.parse("30m"));
        assertEquals(2 * 3_600_000L, Durations.parse("2h"));
        assertEquals(7 * 86_400_000L, Durations.parse("7d"));
        assertEquals(86_400_000L + 12 * 3_600_000L, Durations.parse("1d12h"));
        assertEquals(-1, Durations.parse("bientot"));
        assertEquals(-1, Durations.parse("10"));
        assertEquals(-1, Durations.parse("5m plus tard"));
        assertEquals("1j 12h", Durations.format(Durations.parse("1d12h")));
        assertEquals("30min", Durations.format(Durations.parse("30m")));
    }
    @Test
    void stripsMiniMessageFromRankMetadataOnly() {
        String prefix =
                "<dark_gray>[</dark_gray><gradient:#AA0000:#FF5555><bold>♛ Monarch</bold></gradient>"
                        + "<dark_gray>]</dark_gray> <white>";
        assertEquals("[♛ Monarch]", Text.stripMiniMessage(prefix).strip());
        assertEquals("VIP", Text.stripMiniMessage("<italic>VIP</italic>"));
        assertTrue(Text.forDiscord("<bold>example</bold>").contains("bold"));
    }

    @Test
    void announcementsReachDiscordAsSafePlainText() {
        String raw = "<gradient:#D2A85B:#F0D89A><bold>✦ [ PLAYER SUPPORT ] ✦</bold></gradient> "
                + "<dark_gray>|</dark_gray> <#D9DEE5>Need staff assistance? Use "
                + "<gradient:#72D8C8:#B8E8DC><bold>/report</bold></gradient> to bring an issue directly to our team.</#D9DEE5>";
        assertEquals(Text.forDiscord("✦ [ PLAYER SUPPORT ] ✦ | Need staff assistance? Use /report to bring an issue directly to our team."),
                Text.announcementForDiscord(raw));
        assertEquals(Text.forDiscord("A <player> @everyone **test**"),
                Text.announcementForDiscord("<GRADIENT:red:blue><!bold>A <player> @everyone **test**"));
        assertEquals("ABC", Text.announcementForDiscord("&#AABBCCA§x§1§2§3§4§5§6B&lC"));
    }
}
