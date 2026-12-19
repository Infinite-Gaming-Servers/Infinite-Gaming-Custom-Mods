package com.infinitecommunications.bridge.discord;

import com.infinitecommunications.bridge.util.Text;

/** Keep rank fields separate from the nickname for both Discord delivery methods. */
public record DiscordAuthor(String prefix, String name, String suffix) {
    public DiscordAuthor {
        // Display-name providers may have already applied the same LuckPerms decorations.
        prefix = singleRank(prefix.strip());
        suffix = singleRank(suffix.strip());
        String label = Text.stripMiniMessage(name).strip();
        while (Text.hasRankEdge(label, prefix, true)) {
            label = label.substring(prefix.length()).stripLeading();
        }
        while (Text.hasRankEdge(label, suffix, false)) {
            label = label.substring(0, label.length() - suffix.length()).stripTrailing();
        }
        if (!label.isEmpty()) name = label;
    }

    // Stacked metadata can itself contain two copies of the same complete label.
    private static String singleRank(String rank) {
        int middle = rank.length() / 2;
        if (middle > 0 && (rank.length() & 1) == 1 && rank.charAt(middle) == ' '
                && rank.regionMatches(0, rank, middle + 1, middle)) {
            return rank.substring(0, middle);
        }
        return rank;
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
