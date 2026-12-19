package com.infinitecommunications.bridge.config;

import java.util.List;

import com.infinitecommunications.bridge.discord.DiscordInvite;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Configuration du mod : config/infinite-communications-bridge.toml (type COMMON : jamais envoyee aux clients,
 * ce qui compte puisqu'elle contient le token du bot et le mot de passe MySQL).
 */
public final class BridgeConfig {

    public static final ForgeConfigSpec SPEC;

    // general
    public static final ForgeConfigSpec.ConfigValue<String> SERVER_ID;
    public static final ForgeConfigSpec.ConfigValue<String> SERVER_NAME;
    public static final ForgeConfigSpec.ConfigValue<String> LANGUAGE;
    public static final ForgeConfigSpec.ConfigValue<String> PUBLIC_ADDRESS;
    public static final ForgeConfigSpec.ConfigValue<String> PRESENTATION;

    // database
    public static final ForgeConfigSpec.ConfigValue<String> DB_HOST;
    public static final ForgeConfigSpec.IntValue DB_PORT;
    public static final ForgeConfigSpec.ConfigValue<String> DB_NAME;
    public static final ForgeConfigSpec.ConfigValue<String> DB_USER;
    public static final ForgeConfigSpec.ConfigValue<String> DB_PASSWORD;
    public static final ForgeConfigSpec.ConfigValue<String> DB_PARAMETERS;
    public static final ForgeConfigSpec.ConfigValue<String> DB_TABLE_PREFIX;
    public static final ForgeConfigSpec.IntValue DB_POOL_SIZE;
    public static final ForgeConfigSpec.BooleanValue DB_IMPORT_LEGACY;

    // discord
    public static final ForgeConfigSpec.ConfigValue<String> DISCORD_TOKEN;
    public static final ForgeConfigSpec.ConfigValue<String> DISCORD_GUILD_ID;
    public static final ForgeConfigSpec.ConfigValue<String> DISCORD_INVITE_URL;
    public static final ForgeConfigSpec.ConfigValue<String> DISCORD_CHAT_CHANNEL_ID;
    public static final ForgeConfigSpec.ConfigValue<String> DISCORD_VERIFICATION_CHANNEL_ID;
    public static final ForgeConfigSpec.ConfigValue<String> DISCORD_LOGS_CHANNEL_ID;
    public static final ForgeConfigSpec.ConfigValue<String> DISCORD_PRIMARY_MODE;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DISCORD_STAFF_ROLE_IDS;
    public static final ForgeConfigSpec.ConfigValue<String> DISCORD_TEXT_PREFIX;
    public static final ForgeConfigSpec.BooleanValue DISCORD_VERIFY_COMMAND_ENABLED;
    public static final ForgeConfigSpec.BooleanValue DISCORD_STAFF_ONLY_COMMANDS;

    // chat
    public static final ForgeConfigSpec.BooleanValue CHAT_TO_DISCORD;
    public static final ForgeConfigSpec.BooleanValue CHAT_TO_MINECRAFT;
    public static final ForgeConfigSpec.ConfigValue<String> CHAT_DISCORD_FORMAT;
    public static final ForgeConfigSpec.ConfigValue<String> CHAT_MINECRAFT_FORMAT;
    public static final ForgeConfigSpec.IntValue CHAT_MAX_LENGTH;
    public static final ForgeConfigSpec.BooleanValue CHAT_LUCKPERMS_PREFIX;
    public static final ForgeConfigSpec.BooleanValue CHAT_RANK_PREFIX;
    public static final ForgeConfigSpec.ConfigValue<String> PUBLIC_FORMAT;
    public static final ForgeConfigSpec.ConfigValue<String> GROUP_FORMATS;
    public static final ForgeConfigSpec.ConfigValue<String> JOIN_FORMAT;
    public static final ForgeConfigSpec.ConfigValue<String> LEAVE_FORMAT;
    public static final ForgeConfigSpec.ConfigValue<String> DEATH_FORMAT;
    public static final ForgeConfigSpec.ConfigValue<String> ADVANCEMENT_FORMAT;
    public static final ForgeConfigSpec.BooleanValue CHAT_RANK_SUFFIX;
    public static final ForgeConfigSpec.BooleanValue CHAT_RANK_ANNOUNCEMENTS;
    public static final ForgeConfigSpec.ConfigValue<String> CHAT_WEBHOOK_URL;
    public static final ForgeConfigSpec.ConfigValue<String> CHAT_AVATAR_URL;
    public static final ForgeConfigSpec.BooleanValue CHAT_CROSS_SERVER;
    public static final ForgeConfigSpec.ConfigValue<String> CHAT_CROSS_SERVER_FORMAT;
    public static final ForgeConfigSpec.ConfigValue<String> CHAT_CROSS_SERVER_TAG;
    public static final ForgeConfigSpec.BooleanValue CHAT_STAFF;
    public static final ForgeConfigSpec.ConfigValue<String> CHAT_STAFF_FORMAT;
    public static final ForgeConfigSpec.ConfigValue<String> CHAT_ALERT_FORMAT;
    public static final ForgeConfigSpec.BooleanValue CHAT_CHANNELS;
    public static final ForgeConfigSpec.ConfigValue<String> CHAT_CHANNEL_FORMAT;
    public static final ForgeConfigSpec.IntValue CHAT_CHANNEL_HISTORY;
    public static final ForgeConfigSpec.IntValue CHAT_CHANNEL_HISTORY_HOURS;
    public static final ForgeConfigSpec.BooleanValue CHAT_TYPING;
    public static final ForgeConfigSpec.BooleanValue CHAT_SHARES;
    public static final ForgeConfigSpec.BooleanValue CHAT_TEAM;
    public static final ForgeConfigSpec.BooleanValue CHAT_NO_REPORTS;
    public static final ForgeConfigSpec.BooleanValue CHAT_POLLS;
    public static final ForgeConfigSpec.IntValue CHAT_POLL_MINUTES;
    public static final ForgeConfigSpec.BooleanValue CHAT_OFFLINE_MESSAGES;
    public static final ForgeConfigSpec.IntValue CHAT_OFFLINE_MAX;
    public static final ForgeConfigSpec.IntValue CHAT_OFFLINE_DAYS;
    public static final ForgeConfigSpec.BooleanValue CHAT_OFFLINE_DISCORD;
    public static final ForgeConfigSpec.BooleanValue CHAT_CROSS_SERVER_DEFAULT;
    public static final ForgeConfigSpec.IntValue CHAT_CROSS_SERVER_POLL;

    // status
    public static final ForgeConfigSpec.BooleanValue STATUS_SERVER;
    public static final ForgeConfigSpec.BooleanValue STATUS_JOIN_LEAVE;
    public static final ForgeConfigSpec.BooleanValue STATUS_DEATHS;
    public static final ForgeConfigSpec.BooleanValue STATUS_BOT_PRESENCE;
    public static final ForgeConfigSpec.ConfigValue<String> STATUS_BOT_PRESENCE_SCOPE;

    // verification
    public static final ForgeConfigSpec.BooleanValue VERIFICATION_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<String> VERIFICATION_MODE;
    public static final ForgeConfigSpec.IntValue VERIFICATION_GRACE_SECONDS;
    public static final ForgeConfigSpec.IntValue VERIFICATION_CODE_MINUTES;
    public static final ForgeConfigSpec.BooleanValue VERIFICATION_BLOCK_CHAT;
    public static final ForgeConfigSpec.IntValue VERIFICATION_MAX_ATTEMPTS;
    public static final ForgeConfigSpec.ConfigValue<String> VERIFICATION_ROLE_ID;

    // sanctions
    public static final ForgeConfigSpec.BooleanValue SANCTIONS_TO_DISCORD;
    public static final ForgeConfigSpec.BooleanValue SANCTIONS_FROM_DISCORD_BANS;
    public static final ForgeConfigSpec.IntValue SANCTIONS_POLL_SECONDS;
    public static final ForgeConfigSpec.IntValue SANCTIONS_MAX_WARNS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> SANCTIONS_MUTE_BLOCKED_COMMANDS;

    // signalements
    public static final ForgeConfigSpec.BooleanValue REPORTS_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<String> REPORTS_CHANNEL_ID;
    public static final ForgeConfigSpec.IntValue REPORTS_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.ConfigValue<String> REPORTS_MUTE_DURATION;
    public static final ForgeConfigSpec.ConfigValue<String> REPORTS_BAN_DURATION;

    // securite
    public static final ForgeConfigSpec.BooleanValue SECURITY_EVASION_ALERTS;
    public static final ForgeConfigSpec.IntValue SECURITY_IP_RETENTION_DAYS;
    public static final ForgeConfigSpec.ConfigValue<String> SECURITY_IP_SALT;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Server identity, language, and public address.").push("general");
        SERVER_ID = b.comment("Unique server ID, such as survival or creative. Recorded with each sanction.")
                .define("serverId", "survival");
        SERVER_NAME = b.comment("Name displayed on Discord for this server. Leave blank to omit it.")
                .define("serverName", "");
        LANGUAGE = b.comment("Use en_us for English. Customize messages in config/infinite-communications/lang/.")
                .define("language", "en_us", "en_us"::equals);
        PUBLIC_ADDRESS = b.comment("Public server address. Infinite Communications Chat players on other servers can click a message from",
                "this server to join it. Leave blank to disable the link.")
                .define("publicAddress", "");
        PRESENTATION = b.comment("Discord presentation. Compact uses one bot message per event. Rich uses webhooks with player names and",
                "avatars, and embeds for announcements.")
                .define("presentation", "compact",
                        o -> "compact".equals(o) || "riche".equals(o) || "rich".equals(o));
        b.pop();

        b.comment("MySQL connection. Use the same database and table prefix on every linked server.").push("database");
        DB_HOST = b.define("host", "localhost");
        DB_PORT = b.defineInRange("port", 3306, 1, 65535);
        DB_NAME = b.define("database", "infinite_communications");
        DB_USER = b.define("username", "infinite_communications");
        DB_PASSWORD = b.define("password", "");
        DB_PARAMETERS = b.comment("JDBC parameters appended to the connection URL.")
                .define("jdbcParameters", "useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8");
        DB_TABLE_PREFIX = b.comment("Prefix for tables created by the mod in the database shared between servers.")
                .define("tablePrefix", "ab_");
        DB_POOL_SIZE = b.defineInRange("poolSize", 4, 2, 32);
        DB_IMPORT_LEGACY = b.comment("Import player names, UUIDs, and last activity from the legacy players table at startup. The legacy table",
                "is read-only.")
                .define("importLegacyPlayers", true);
        b.pop();

        b.comment("Discord bot credentials, invite link, channels, and staff commands.").push("discord");
        DISCORD_TOKEN = b.comment("Discord bot token. Keep it private.")
                .define("token", "");
        DISCORD_GUILD_ID = b.comment("Discord server ID.").define("guildId", "");
        DISCORD_INVITE_URL = b.comment("Public Discord invite URL shown by /discord and in account verification.",
                        "Use https://discord.gg/<code> or https://discord.com/invite/<code>. Leave blank to hide it.")
                .define("inviteUrl", "", value -> value instanceof String url && (url.isBlank() || DiscordInvite.isInviteUrl(url)));
        DISCORD_CHAT_CHANNEL_ID = b.comment("Discord channel to relay to and from Minecraft chat.").define("chatChannelId", "");
        DISCORD_VERIFICATION_CHANNEL_ID = b.comment("Optional channel for !verify. The /verify slash command works in any channel.")
                .define("verificationChannelId", "");
        DISCORD_LOGS_CHANNEL_ID = b.comment("Staff log channel ID for sanctions and account links.").define("logsChannelId", "");
        DISCORD_PRIMARY_MODE = b.comment("The primary server handles slash commands, verification, Discord bans, and expirations. Auto elects a",
                "primary using a database lock and fails over within syncIntervalSeconds. Always suits single-server",
                "deployments. Never disables primary duties.")
                .define("primaryMode", "auto", o -> "auto".equals(o) || "always".equals(o) || "never".equals(o));
        DISCORD_STAFF_ROLE_IDS = b.comment("Discord role IDs allowed to use /mc in addition to users with the Ban Members permission.")
                .defineListAllowEmpty("staffRoleIds", List.of(), o -> o instanceof String);
        DISCORD_TEXT_PREFIX = b.comment("Text command prefix, such as !verify.").define("textCommandPrefix", "!");
        DISCORD_VERIFY_COMMAND_ENABLED = b.comment(
                "Enable /verify on this Discord application. Keep enabled on one application per shared network.",
                "Disable on secondary bots to remove their existing /verify commands. Use the same setting wherever a token is reused.")
                .define("verifyCommandEnabled", true);
        DISCORD_STAFF_ONLY_COMMANDS = b.comment("Restrict /verify and /online to staff with the Ban Members permission, useful while testing.")
                .define("staffOnlyCommands", false);
        b.pop();

        b.comment("Native chat formatting. Supports MiniMessage gradients, rainbow, hex and legacy colors.").push("formatting");
        PUBLIC_FORMAT = b.comment("Placeholders: {prefix}, {player}, {suffix}, {message}. Only templates and ranks interpret color codes.")
                .define("chat", "{prefix}<white>{player}</white>{suffix} <gradient:#38bdf8:#a78bfa>»</gradient> {message}");
        GROUP_FORMATS = b.comment("Optional LuckPerms primary group overrides separated by ||. Example: owner={prefix}<gold>{player}</gold>{suffix} » {message}")
                .define("groups", "");
        JOIN_FORMAT = b.comment("Leave event formats blank to keep the original messages. Join and leave support {prefix}, {player}, {suffix}.")
                .define("join", "");
        LEAVE_FORMAT = b.define("leave", "");
        DEATH_FORMAT = b.comment("Use {death_message} for the original death message.").define("death", "");
        ADVANCEMENT_FORMAT = b.comment("Use {player} and {advancement} for the original name and achievement.")
                .define("advancement", "");
        b.pop();

        b.comment("Message relay, ranks, and Minecraft chat features.").push("chat");
        CHAT_TO_DISCORD = b.comment("Discord relay", "Send Minecraft chat to Discord.").define("minecraftToDiscord", true);
        CHAT_TO_MINECRAFT = b.comment("Send Discord chat to Minecraft.").define("discordToMinecraft", true);
        CHAT_DISCORD_FORMAT = b.comment("Discord message format. Variables: {prefix} {name} {suffix} {message} {server}")
                .define("discordFormat", "**{prefix}{name}{suffix}** » {message}");
        CHAT_MINECRAFT_FORMAT = b.comment("In-game format with ampersand color codes. Variables: {name} {message}")
                .define("minecraftFormat", "&9[Discord] &f{name}&7 » &f{message}");
        CHAT_MAX_LENGTH = b.comment("Maximum length of Discord messages relayed in game.")
                .defineInRange("maxLength", 256, 16, 2000);
        CHAT_LUCKPERMS_PREFIX = b.comment("", "LuckPerms ranks", "Show each player's LuckPerms prefix and suffix on Discord.")
                .define("luckPermsPrefix", true);
        CHAT_RANK_PREFIX = b.define("rankPrefix", true);
        CHAT_RANK_SUFFIX = b.define("rankSuffix", true);
        CHAT_RANK_ANNOUNCEMENTS = b.comment("Show LuckPerms ranks in Minecraft join and leave messages.")
                .define("rankAnnouncements", true);
        CHAT_WEBHOOK_URL = b.comment("", "Discord webhooks", "Chat channel webhook URL. When set, relayed messages use player names and avatars. Leave blank to use the",
                "bot.")
                .define("webhookUrl", "");
        CHAT_AVATAR_URL = b.comment("Avatar image URL. Variables: {uuid} {name}")
                .define("avatarUrl", "https://mc-heads.net/avatar/{uuid}/64");
        CHAT_CROSS_SERVER = b.comment("", "Cross-server chat", "Relay chat between servers in the network through the shared database. Enable on each participating",
                "server.")
                .define("crossServer", false);
        CHAT_CROSS_SERVER_FORMAT = b.comment("Cross-server chat format. Variables: {server} {prefix} {name} {message}")
                .define("crossServerFormat", "&8[{server}] &f{prefix}{name}&7 : &f{message}");
        CHAT_CROSS_SERVER_TAG = b.comment("Prefix for messages already formatted on the sending server. Use {server} for its name.")
                .define("crossServerTag", "&8[{server}] ");
        CHAT_CROSS_SERVER_DEFAULT = b.comment("Show cross-server chat to players by default. Players can change this with /chat.")
                .define("crossServerByDefault", true);
        CHAT_CROSS_SERVER_POLL = b.comment("How often to check for cross-server messages, in seconds.")
                .defineInRange("crossServerIntervalSeconds", 2, 1, 30);
        CHAT_STAFF = b.comment("", "Staff chat and alerts", "Shared staff chat via /sc or the Infinite Communications Chat Staff tab. Also receives alerts.",
                "Permission: infinite_communications_bridge.chat.staff")
                .define("staffChat", true);
        CHAT_STAFF_FORMAT = b.comment("Staff chat format. Variables: {server} {name} {message}")
                .define("staffFormat", "&c[Staff] &8[{server}] &f{name}&7 : &f{message}");
        CHAT_ALERT_FORMAT = b.comment("In-game staff alert format. Variables: {server} {message}")
                .define("alertFormat", "&c[Alert] &8[{server}] &e{message}");
        CHAT_CHANNELS = b.comment("", "Topic channels", "Staff can create network-wide topic channels with /channel create. Players join with /channel join.")
                .define("channels", true);
        CHAT_CHANNEL_FORMAT = b.comment("Topic channel message format. Variables: {channel} {server} {name} {message}")
                .define("channelFormat", "&b[#{channel}] &8[{server}] &f{name}&7 : &f{message}");
        CHAT_CHANNEL_HISTORY = b.comment("Recent messages shown on joining a channel. Set to 0 to disable.")
                .defineInRange("channelHistory", 20, 0, 100);
        CHAT_CHANNEL_HISTORY_HOURS = b.comment("Channel history retention in hours.")
                .defineInRange("channelHistoryHours", 2, 1, 720);
        CHAT_TYPING = b.comment("", "Local chat and teams", "Show Infinite Communications Chat typing indicators to other players on this server.")
                .define("typingIndicator", true);
        CHAT_SHARES = b.comment("Share held items, inventories, ender chests, and positions with [item], [inv], [ender], and [pos].")
                .define("shares", true);
        CHAT_TEAM = b.comment("Show the local team chat tab with FTB Teams and Infinite Communications Chat.")
                .define("teamTab", true);
        CHAT_NO_REPORTS = b.comment("Send unsigned player chat so it cannot be reported to Mojang. Overrides enforce-secure-profile in",
                "server.properties.")
                .define("noChatReports", true);
        CHAT_POLLS = b.comment("", "Polls", "Allow staff to create network-wide polls with /poll.")
                .define("polls", true);
        CHAT_POLL_MINUTES = b.comment("Default poll duration in minutes.")
                .defineInRange("pollMinutes", 10, 1, 10080);
        CHAT_OFFLINE_MESSAGES = b.comment("", "Offline messages", "Deliver /msg to a known offline player when they next join any server in the network.")
                .define("offlineMessages", true);
        CHAT_OFFLINE_MAX = b.comment("Maximum pending messages per player.")
                .defineInRange("offlineMessagesMax", 20, 1, 200);
        CHAT_OFFLINE_DAYS = b.comment("Retention period for undelivered messages, in days.")
                .defineInRange("offlineMessagesDays", 30, 1, 365);
        CHAT_OFFLINE_DISCORD = b.comment("Notify players by Discord direct message if they have linked accounts.")
                .define("offlineMessagesDiscord", true);
        b.pop();

        b.comment("Discord announcements and the online player count.").push("status");
        STATUS_SERVER = b.comment("Announce server startup and shutdown.").define("serverStartStop", true);
        STATUS_JOIN_LEAVE = b.define("joinLeave", true);
        STATUS_DEATHS = b.define("deaths", true);
        STATUS_BOT_PRESENCE = b.comment("Display the online player count in the primary Discord bot presence. Leave disabled if another",
                "application manages the presence.")
                .define("botPresence", true);
        STATUS_BOT_PRESENCE_SCOPE = b.comment("Use local for this server's own count. Give each server its own bot token.",
                        "Use network for the shared total on the primary bot.")
                .define("botPresenceScope", "network", value -> "network".equals(value) || "local".equals(value));
        b.pop();

        b.comment("Account linking and access for unverified players.").push("verification");
        VERIFICATION_ENABLED = b.define("enabled", true);
        VERIFICATION_MODE = b.comment("Grace lets players play for graceSeconds with their code visible before disconnecting. Kick disconnects",
                "immediately and shows the code on the disconnect screen.")
                .define("mode", "grace", o -> "grace".equals(o) || "kick".equals(o));
        VERIFICATION_GRACE_SECONDS = b.defineInRange("graceSeconds", 120, 10, 3600);
        VERIFICATION_CODE_MINUTES = b.comment("Verification code lifetime in minutes.").defineInRange("codeValidityMinutes", 10, 1, 1440);
        VERIFICATION_BLOCK_CHAT = b.comment("Block chat for unverified players.").define("blockChatWhileUnverified", true);
        VERIFICATION_MAX_ATTEMPTS = b.comment("Invalid code attempts allowed per Discord user in a 10-minute window.")
                .defineInRange("maxAttempts", 5, 1, 50);
        VERIFICATION_ROLE_ID = b.comment("Discord role granted after verification. Leave blank to grant no role.").define("verifiedRoleId", "");
        b.pop();

        b.comment("Synchronization of bans, mutes, and warnings.").push("sanctions");
        SANCTIONS_TO_DISCORD = b.comment("Apply Minecraft bans and mutes to linked Discord accounts as bans and timeouts.")
                .define("applyToDiscord", true);
        SANCTIONS_FROM_DISCORD_BANS = b.comment("Apply Discord bans and unbans to the linked Minecraft account.")
                .define("discordBansToMinecraft", true);
        SANCTIONS_POLL_SECONDS = b.comment("How often to synchronize sanctions and expirations through the shared database, in seconds.")
                .defineInRange("syncIntervalSeconds", 15, 5, 300);
        SANCTIONS_MAX_WARNS = b.defineInRange("maxWarns", 3, 1, 100);
        SANCTIONS_MUTE_BLOCKED_COMMANDS = b.comment("Commands unavailable to muted players.")
                .defineListAllowEmpty("muteBlockedCommands",
                        List.of("msg", "tell", "w", "me", "teammsg", "tm", "r", "reply", "say"),
                        o -> o instanceof String);
        b.pop();

        b.comment("Player reports and Discord moderation buttons.").push("reports");
        REPORTS_ENABLED = b.comment("Enable the in-game /report command and forward reports to staff on Discord.")
                .define("enabled", true);
        REPORTS_CHANNEL_ID = b.comment("Report channel. Leave blank to use the staff log channel.")
                .define("channelId", "");
        REPORTS_COOLDOWN_SECONDS = b.comment("Minimum time between reports from the same player, in seconds.")
                .defineInRange("cooldownSeconds", 60, 0, 3600);
        REPORTS_MUTE_DURATION = b.comment("Mute duration applied by the staff channel button.")
                .define("muteButtonDuration", "1h");
        REPORTS_BAN_DURATION = b.comment("Ban duration applied by the staff channel button.")
                .define("banButtonDuration", "1d");
        b.pop();

        b.comment("Address fingerprinting and ban evasion alerts.").push("security");
        SECURITY_EVASION_ALERTS = b.comment("Alert staff if a player connects from the same address as a banned account. Alerts carry no automatic",
                "sanction. Shared networks can produce false positives.")
                .define("banEvasionAlerts", true);
        SECURITY_IP_RETENTION_DAYS = b.comment("Address fingerprint retention in days.")
                .defineInRange("ipRetentionDays", 90, 1, 3650);
        SECURITY_IP_SALT = b.comment("Salt for hashing addresses, generated on first startup. Addresses are hashed before storage. Changing the",
                "salt clears detection history.")
                .define("ipSalt", "");
        b.pop();

        SPEC = b.build();
    }

    private BridgeConfig() {
    }

    /** Lit un ID Discord (snowflake) stocke en texte ; 0 si vide ou invalide. */
    public static long snowflake(ForgeConfigSpec.ConfigValue<String> value) {
        String raw = value.get().trim();
        if (raw.isEmpty()) {
            return 0L;
        }
        try {
            return Long.parseUnsignedLong(raw);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** Style riche : webhook pour les joueurs et encarts pour les annonces. */
    public static boolean isRichPresentation() {
        String value = PRESENTATION.get();
        return "riche".equals(value) || "rich".equals(value);
    }

    public static boolean isKickMode() {
        return "kick".equals(VERIFICATION_MODE.get());
    }
}
