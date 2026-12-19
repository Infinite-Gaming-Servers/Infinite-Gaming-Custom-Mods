package com.infinitecommunications.bridge.compat;

import com.infinitecommunications.bridge.platform.Platform;
import com.infinitecommunications.bridge.config.BridgeConfig;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import java.util.UUID;
import java.util.regex.Pattern;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;

import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;

/** Prefixe LuckPerms d'un joueur. Ne touche aux classes LuckPerms que si le mod est installe. */
public final class LuckPermsHook {

    private static Boolean available;

    private LuckPermsHook() {
    }

    public static Rank rank(UUID uuid) {
        if (available == null) {
            available = Platform.isModLoaded("luckperms");
        }
        if (!available) {
            return EMPTY;
        }
        try {
            return Internal.rank(uuid);
        } catch (Throwable t) {
            return EMPTY;
        }
    }

    private static final Rank EMPTY = new Rank(null, null);
    private static final Pattern CODES = Pattern.compile(
            "(?i)[&§]x(?:[&§][0-9a-f]){6}|[&§]#[0-9a-f]{6}|[&§][0-9a-fk-or]");


    private static final MiniMessage MINI_MESSAGE = MiniMessage.builder()
            .tags(TagResolver.resolver(StandardTags.color(), StandardTags.decorations(), StandardTags.gradient(),
                    StandardTags.rainbow(), StandardTags.transition(), StandardTags.reset()))
            .build();

    public static Component decorateAnnouncement(ServerPlayer player, Component message) {
        if (!BridgeConfig.CHAT_RANK_ANNOUNCEMENTS.get() || Platform.isModLoaded("relpchatprefix")
                || !(message.getContents() instanceof TranslatableContents translation)) {
            return message;
        }
        Rank rank = rank(player.getUUID());
        String template = translation.getKey().equals("multiplayer.player.left")
                ? BridgeConfig.LEAVE_FORMAT.get() : BridgeConfig.JOIN_FORMAT.get();
        if (!template.isBlank()) {
            return render(template, rank, player.getGameProfile().getName(), null);
        }
        if (rank.isEmpty()) {
            return message;
        }
        Object[] arguments = translation.getArgs().clone();
        if (arguments.length == 0 || !(arguments[0] instanceof Component name)) {
            return message;
        }
        arguments[0] = rank.decorate(name);
        return Component.translatableWithFallback(translation.getKey(), translation.getFallback(), arguments)
                .setStyle(message.getStyle());
    }

    private static String plainRankText(String text) {
        return CODES.matcher(MINI_MESSAGE.stripTags(text)).replaceAll("").strip();
    }

    public record Rank(String prefix, String suffix) {
        public Rank {
            prefix = prefix == null ? "" : prefix;
            suffix = suffix == null ? "" : suffix;
        }

        public String plainPrefix() {
            return plainRankText(prefix);
        }

        public String plainSuffix() {
            return plainRankText(suffix);
        }

        public boolean isEmpty() {
            return plainPrefix().isEmpty() && plainSuffix().isEmpty();
        }

        private static boolean hasEdge(String name, String rank, boolean prefix) {
            if (!(prefix ? name.startsWith(rank) : name.endsWith(rank))) {
                return false;
            }
            if (name.length() == rank.length()) {
                return false;
            }
            int edge = prefix ? rank.length() - 1 : 0;
            int adjacent = prefix ? rank.length() : name.length() - rank.length() - 1;
            // A rank like "Mod" must still appear on a player named "Modern".
            return !isUsernameChar(rank.charAt(edge)) || !isUsernameChar(name.charAt(adjacent));
        }

        private static boolean isUsernameChar(char c) {
            return Character.isLetterOrDigit(c) || c == '_';
        }

        public Component decorate(Component name) {
            String visible = plainRankText(name.getString());
            String left = plainPrefix();
            String right = plainSuffix();
            boolean addPrefix = !left.isEmpty() && !hasEdge(visible, left, true);
            boolean addSuffix = !right.isEmpty() && !hasEdge(visible, right, false);
            if (!addPrefix && !addSuffix) {
                return name;
            }
            var result = Component.empty();
            if (addPrefix) {
                result.append(parse(prefix.stripTrailing())).append(" ");
            }
            result.append(name);
            if (addSuffix) {
                result.append(" ").append(parse(suffix.stripLeading()));
            }
            return result;
        }
    }

    public static Component systemMessage(Component original) {
        if (!(original.getContents() instanceof TranslatableContents translation)) {
            return original;
        }
        String key = translation.getKey();
        Object[] args = translation.getArgs();
        if (key.startsWith("death.")) {
            String template = BridgeConfig.DEATH_FORMAT.get();
            if (template.contains("{death_message}")) {
                return insertEvent(template.replace("{death_message}", "\uE001"), original, null);
            }
        } else if (key.startsWith("chat.type.advancement.") && args.length >= 2
                && args[0] instanceof Component player && args[1] instanceof Component achievement) {
            String template = BridgeConfig.ADVANCEMENT_FORMAT.get();
            if (template.contains("{advancement}")) {
                return insertEvent(template.replace("{player}", "\uE001").replace("{advancement}", "\uE002"),
                        player, achievement);
            }
        }
        return original;
    }

    private static Component insertEvent(String template, Component first, Component second) {
        var result = Component.empty();
        parse(template).visit((style, text) -> {
            int start = 0;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '\uE001' || (c == '\uE002' && second != null)) {
                    result.append(Component.literal(text.substring(start, i)).setStyle(style));
                    result.append(Component.empty().setStyle(style).append(c == '\uE001' ? first : second));
                    start = i + 1;
                }
            }
            result.append(Component.literal(text.substring(start)).setStyle(style));
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return result;
    }

    private static String colors(String input) {
        return CODES.matcher(input).replaceAll(match -> {
            String code = match.group();
            if (code.length() > 2) {
                return "<#" + code.substring(2).replace("&", "").replace("§", "") + ">";
            }
            ChatFormatting format = ChatFormatting.getByCode(Character.toLowerCase(code.charAt(1)));
            if (format == ChatFormatting.RESET) {
                return "<reset>";
            }
            return (format.isColor() ? "<reset>" : "") + "<" + format.getName() + ">";
        });
    }

    /** Staff announcements use the same formatting-only tags as rank prefixes. */
    public static Component formatAnnouncement(String text) {
        try {
            return parse(text);
        } catch (RuntimeException invalidMarkup) {
            return Component.literal(com.infinitecommunications.bridge.util.Text.colorize(text));
        }
    }

    private static Component parse(String text) {
        return convert(MINI_MESSAGE.deserialize(colors(text)));
    }

    private static Component convert(net.kyori.adventure.text.Component value) {
        String json = GsonComponentSerializer.gson().serialize(value);
        return Component.Serializer.fromJson(json, RegistryAccess.EMPTY);
    }

    public static Component serverTag(String template, String server) {
        return convert(MINI_MESSAGE.deserialize(colors(template.replace("{server}", "<icserver>")),
                Placeholder.unparsed("icserver", server)));
    }

    public static Component publicChat(ServerPlayer player, Component body) {
        String template = BridgeConfig.PUBLIC_FORMAT.get();
        String overrides = BridgeConfig.GROUP_FORMATS.get();
        if (!overrides.isBlank() && Platform.isModLoaded("luckperms")) {
            String group = Internal.group(player.getUUID());
            for (String entry : overrides.split("\\|\\|")) {
                int split = entry.indexOf('=');
                if (split > 0 && entry.substring(0, split).trim().equalsIgnoreCase(group)) {
                    template = entry.substring(split + 1).strip();
                    break;
                }
            }
        }
        return render(template, rank(player.getUUID()), player.getGameProfile().getName(),
                com.infinitecommunications.bridge.chat.Nicknames.display(player), body);
    }

    // Keep player input and interactive item components outside the markup parser.
    static Component render(String template, Rank rank, String player, Component body) {
        return render(template, rank, player, player, body);
    }

    private static Component render(String template, Rank rank, String player, String display, Component body) {
        String marker = "\uE000";
        if (body != null && (!template.contains("{message}") || template.contains(marker) || template.indexOf("{message}") != template.lastIndexOf("{message}"))) {
            template = "{prefix}{player}{suffix} » {message}";
        }
        String layout = template.replace("{prefix} ", "{prefix}").replace(" {suffix}", "{suffix}")
                .replace("{prefix}", "<icprefix>").replace("{suffix}", "<icsuffix>")
                .replace("{player}", "<icplayer>").replace("{name}", "<icplayer>")
                .replace("{message}", marker);
        var blank = net.kyori.adventure.text.Component.empty();
        var prefix = rank.plainPrefix().isBlank() ? blank :
                MINI_MESSAGE.deserialize(colors(rank.prefix().stripTrailing())).appendSpace();
        var suffix = rank.plainSuffix().isBlank() ? blank :
                net.kyori.adventure.text.Component.space().append(MINI_MESSAGE.deserialize(colors(rank.suffix().stripLeading())));
        Component line = convert(MINI_MESSAGE.deserialize(colors(layout),
                Placeholder.component("icprefix", prefix), Placeholder.component("icsuffix", suffix),
                Placeholder.unparsed("icplayer", display)));
        var result = Component.empty();
        var click = new net.minecraft.network.chat.ClickEvent(
                net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/msg " + player + " ");
        var hover = new net.minecraft.network.chat.HoverEvent(
                net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.literal("Message " + player));
        line.visit((style, text) -> {
            int index = body == null ? -1 : text.indexOf(marker);
            if (index < 0) {
                result.append(Component.literal(text).setStyle(style.withClickEvent(click).withHoverEvent(hover)));
            } else {
                result.append(Component.literal(text.substring(0, index)).setStyle(style));
                result.append(Component.empty().setStyle(style).append(body));
                result.append(Component.literal(text.substring(index + 1)).setStyle(style));
            }
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return result;
    }


    private static final class Internal {
        static String group(UUID uuid) {
            User user = LuckPermsProvider.get().getUserManager().getUser(uuid);
            return user == null ? "" : user.getPrimaryGroup();
        }

        static Rank rank(UUID uuid) {
            User user = LuckPermsProvider.get().getUserManager().getUser(uuid);
            if (user == null) {
                return EMPTY;
            }
            var meta = user.getCachedData().getMetaData();
            return new Rank(BridgeConfig.CHAT_RANK_PREFIX.get() ? meta.getPrefix() : null,
                    BridgeConfig.CHAT_RANK_SUFFIX.get() ? meta.getSuffix() : null);
        }
    }
}
