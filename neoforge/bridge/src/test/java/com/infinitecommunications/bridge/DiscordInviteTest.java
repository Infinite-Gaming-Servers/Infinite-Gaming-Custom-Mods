package com.infinitecommunications.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.infinitecommunications.bridge.discord.DiscordInvite;
import org.junit.jupiter.api.Test;

class DiscordInviteTest {
    @Test
    void acceptsDiscordInviteLinks() {
        assertTrue(DiscordInvite.isInviteUrl("https://discord.gg/example"));
        assertTrue(DiscordInvite.isInviteUrl(" https://discord.com/invite/example-code_123 "));
    }

    @Test
    void rejectsLinksThatAreNotDiscordInvites() {
        assertFalse(DiscordInvite.isInviteUrl(""));
        assertFalse(DiscordInvite.isInviteUrl("http://discord.gg/example"));
        assertFalse(DiscordInvite.isInviteUrl("https://discord.gg.example.com/example"));
        assertFalse(DiscordInvite.isInviteUrl("https://discord.gg@example.com/example"));
        assertFalse(DiscordInvite.isInviteUrl("https://discord.com/channels/123"));
        assertFalse(DiscordInvite.isInviteUrl("https://discord.com/api/webhooks/123/token"));
    }
}
