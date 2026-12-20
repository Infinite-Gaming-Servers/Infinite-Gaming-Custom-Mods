package com.infinitecommunications.chat;

import java.util.LinkedHashSet;
import java.util.List;

import com.infinitecommunications.chat.config.ConfigSpec;

/** Reglages du joueur, modifiables depuis le menu des mods (bouton Config d'InfiniteCommunicationsChat). */
public final class ChatConfig {

    public static final ConfigSpec SPEC;

    public static final ConfigSpec.ConfigValue<List<? extends String>> TAB_ORDER;
    public static final ConfigSpec.ConfigValue<List<? extends String>> HIDDEN_TABS;
    private static final List<String> DEFAULT_HIDDEN = List.of("global", "staff");
    private static final ConfigSpec.BooleanValue VISIBILITY_DEFAULTS_APPLIED;
    public static final ConfigSpec.BooleanValue SYSTEM_IN_ALL;
    public static final ConfigSpec.BooleanValue REMEMBER_TAB;
    public static final ConfigSpec.ConfigValue<String> LAST_TAB;
    public static final ConfigSpec.IntValue HISTORY;
    public static final ConfigSpec.BooleanValue ROOMS_VIEW;
    public static final ConfigSpec.ConfigValue<String> ROOMS_THEME;
    public static final ConfigSpec.ConfigValue<String> CUSTOM_COLORS;
    public static final ConfigSpec.ConfigValue<String> TRANSLATION;

    public static final ConfigSpec.BooleanValue MENTIONS;
    public static final ConfigSpec.BooleanValue MENTION_PLAIN_NAME;
    public static final ConfigSpec.BooleanValue MENTION_SOUND;

    public static final ConfigSpec.BooleanValue TIMESTAMPS;
    public static final ConfigSpec.BooleanValue TIMESTAMP_HOVER;
    public static final ConfigSpec.BooleanValue HEADS;
    public static final ConfigSpec.BooleanValue GROUP_REPEATS;
    public static final ConfigSpec.BooleanValue VOICE_HUD;
    public static final ConfigSpec.BooleanValue ABSENCE_SUMMARY;
    public static final ConfigSpec.ConfigValue<List<? extends String>> UNTRANSLATED_ROOMS;
    public static final ConfigSpec.BooleanValue ADDON_HINT_SEEN;
    public static final ConfigSpec.BooleanValue TOASTS;
    public static final ConfigSpec.ConfigValue<List<? extends String>> MUTED_ROOMS;

    public static final ConfigSpec.BooleanValue UNSIGNED_CHAT;
    public static final ConfigSpec.BooleanValue HIDE_UNSECURE_WARNING;

    public static final ConfigSpec.BooleanValue BUBBLES;
    public static final ConfigSpec.IntValue BUBBLE_DISTANCE;

    public static final ConfigSpec.BooleanValue SHOW_TYPING;
    public static final ConfigSpec.BooleanValue SEND_TYPING;

    public static final ConfigSpec.ConfigValue<List<? extends String>> FILTERS;

    /** Onglets fixes, dans l'ordre par defaut. */
    public static final List<String> DEFAULT_ORDER = List.of("all", "global", "server", "private", "team", "staff", "system");

    static {
        ConfigSpec.Builder b = new ConfigSpec.Builder();

        b.push("tabs", "Chat tabs, message history, and optional Rooms settings.");
        TAB_ORDER = b.comment("Order of the built-in tabs: all, global, server, private, team, staff, system. Channel and conversation",
                "tabs follow them.")
                .defineListAllowEmpty("order", DEFAULT_ORDER, () -> "", o -> o instanceof String s && DEFAULT_ORDER.contains(s));
        HIDDEN_TABS = b.comment("Built-in tabs to hide. The all tab is always available.")
                .defineListAllowEmpty("hidden", DEFAULT_HIDDEN, () -> "", o -> o instanceof String s && DEFAULT_ORDER.contains(s));
        VISIBILITY_DEFAULTS_APPLIED = b.comment("Tracks the one-time Global and Staff update. Change tab visibility in Chat settings.")
                .define("visibilityDefaultsApplied", false);
        SYSTEM_IN_ALL = b.comment("Include system messages, announcements, and command replies in the All tab.")
                .define("systemInAll", true);
        REMEMBER_TAB = b.comment("Reopen the last selected tab after connecting.")
                .define("rememberTab", true);
        LAST_TAB = b.comment("Last selected tab. Updated automatically.")
                .define("lastTab", "all");
        HISTORY = b.comment("Maximum messages retained in memory across all chat tabs.")
                .defineInRange("history", 1000, 100, 20000);
        ROOMS_VIEW = b.comment("Open Rooms with the chat key on supported servers. Use the chat toolbar to change this choice.")
                .define("roomsView", false);
        ROOMS_THEME = b.comment("Choose a community theme, a standard preset or Custom in Appearance.")
                .define("roomsTheme", "infinite_communications", o -> o instanceof String id && java.util.Set.of(
                        "dark", "light", "infinite_communications", "midnight", "grove", "ember", "bloom", "spectrum", "glacier", "matcha", "noir", "oled", "oled_violet", "oled_cyan", "atm10", "soulrend", "cobbleverse", "cte2", "custom").contains(id));
        CUSTOM_COLORS = b.comment("RGB hex colors for background, sidebar, input, message, muted, accent, secondary and selection.")
                .define("customColors", "172637 122031 0B1623 E1EDF6 A6BCCF 72E2D3 B2AEFF 2B465D",
                        o -> o instanceof String value && value.matches("(?i)[0-9a-f]{6}( [0-9a-f]{6}){7}"));
        TRANSLATION = b.comment("Show English translations when available, or off for original text.")
                .define("translation", "en", o -> "en".equals(o) || "off".equals(o));
        b.pop();

        b.push("mentions", "Mention highlighting and sounds.");
        MENTIONS = b.comment("Highlight messages that mention you with @yourname.")
                .define("enabled", true);
        MENTION_PLAIN_NAME = b.comment("Also count your name without an @ as a mention.")
                .define("plainName", false);
        MENTION_SOUND = b.comment("Play a sound when you are mentioned.")
                .define("sound", true);
        b.pop();

        b.push("display", "Message appearance and notifications.");
        TIMESTAMPS = b.comment("Show the time before each message.")
                .define("timestamps", false);
        TIMESTAMP_HOVER = b.comment("Show a message timestamp on hover.")
                .define("timestampHover", true);
        HEADS = b.comment("Show the player avatar next to messages.")
                .define("heads", true);
        GROUP_REPEATS = b.comment("Group consecutive identical messages into one line with a repeat count.")
                .define("groupRepeats", true);
        UNTRANSLATED_ROOMS = b.comment("Rooms to display in the original language, such as staff.")
                .defineListAllowEmpty("untranslatedRooms", List.of(), () -> "", o -> o instanceof String);
        ABSENCE_SUMMARY = b.comment("Summarize missed mentions and private messages when you connect.")
                .define("absenceSummary", true);
        ADDON_HINT_SEEN = b.comment("Whether the Rooms addon hint has already been shown.")
                .define("addonHintSeen", false);
        VOICE_HUD = b.comment("Show your voice room and current speakers in the top-left overlay.")
                .define("voiceHud", true);
        TOASTS = b.comment("Show in-game notifications for private messages and mentions.")
                .define("toasts", true);
        MUTED_ROOMS = b.comment("Rooms with unread counts and alerts muted.")
                .defineListAllowEmpty("mutedRooms", List.of(), () -> "", o -> o instanceof String);
        b.pop();

        b.push("privacy", "Signed chat and connection warnings.");
        UNSIGNED_CHAT = b.comment("Send unsigned chat when the server allows it. Mojang reporting requires signed chat.")
                .define("unsignedChat", true);
        HIDE_UNSECURE_WARNING = b.comment("Hide the warning about unsigned chat when connecting.")
                .define("hideUnsecureWarning", true);
        b.pop();

        b.push("bubbles", "Typing bubbles above nearby players.");
        BUBBLES = b.comment("Show a chat bubble over nearby players while they type.")
                .define("visible", true);
        BUBBLE_DISTANCE = b.comment("Maximum distance to show chat bubbles, in blocks.")
                .defineInRange("distance", 24, 4, 64);
        b.pop();

        b.push("typing", "Who can see typing indicators.");
        SHOW_TYPING = b.comment("Show who is typing while chat is open.")
                .define("show", true);
        SEND_TYPING = b.comment("Let other players see when you are typing.")
                .define("send", true);
        b.pop();

        b.push("filters", "System messages hidden by matching text.");
        FILTERS = b.comment("Hide system messages containing any of these phrases, regardless of capitalization.")
                .defineListAllowEmpty("hide", List.of(), () -> "", o -> o instanceof String s && !s.isBlank());
        b.pop();

        SPEC = b.build();
    }

    // Older configs already contain a hidden list, so changing the default alone cannot update them.
    static void migrateTabVisibility() {
        if (VISIBILITY_DEFAULTS_APPLIED.get()) return;

        var hidden = new LinkedHashSet<String>(HIDDEN_TABS.get());
        hidden.addAll(DEFAULT_HIDDEN);
        HIDDEN_TABS.set(List.copyOf(hidden));
        VISIBILITY_DEFAULTS_APPLIED.set(true);
        SPEC.save();
    }

    private ChatConfig() {
    }
}
