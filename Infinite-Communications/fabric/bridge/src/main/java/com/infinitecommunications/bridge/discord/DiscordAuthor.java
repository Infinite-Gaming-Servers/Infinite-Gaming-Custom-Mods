package com.infinitecommunications.bridge.discord;

import com.infinitecommunications.bridge.util.Text;

/** Keep rank fields separate from the nickname for both Discord delivery methods. */
public record DiscordAuthor(String prefix, String name, String suffix) {
    public DiscordAuthor {
        // Display-name providers may have already applied the same LuckPerms decorations.
        prefix = Text.singleRank(prefix.strip());
        suffix = Text.singleRank(suffix.strip());
        String label = Text.stripMiniMessage(name).strip();
        if (!label.isEmpty()) name = Text.withoutRankEdges(label, prefix, suffix);
    }

    public String webhookName() {
        return (prefix.isEmpty() ? "" : prefix + " ") + name + (suffix.isEmpty() ? "" : " " + suffix);
    }

    public String botLine(String format, String server, String escapedMessage) {
        return Text.fill(format,
                "prefix", prefix.isEmpty() ? "" : Text.forDiscord(prefix) + " ",
                "name", Text.forDiscord(name),
                "suffix", suffix.isEmpty() ? "" : " " + Text.forDiscord(suffix),
                "server", server.isBlank() ? "" : Text.forDiscord(server),
                "message", escapedMessage);
    }
}
