package com.infinitegamingservers.progression;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.regex.Pattern;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

final class NicknameRanks {
    private static final String FTB_PLAYER_DATA = "dev.ftb.mods.ftbessentials.util.FTBEPlayerData";
    private static final Pattern LEGACY = Pattern.compile(
            "(?i)[&§]x(?:[&§][0-9a-f]){6}|[&§]#[0-9a-f]{6}|[&§][0-9a-fk-or]");
    private static final MiniMessage MINI_MESSAGE = MiniMessage.builder()
            .tags(TagResolver.resolver(StandardTags.color(), StandardTags.decorations(), StandardTags.gradient(),
                    StandardTags.rainbow(), StandardTags.transition(), StandardTags.reset()))
            .build();
    private final Method getData;
    private final Method getNick;
    private boolean warned;

    private NicknameRanks(Method getData, Method getNick) {
        this.getData = getData;
        this.getNick = getNick;
    }

    static NicknameRanks find() {
        try {
            var data = Class.forName(FTB_PLAYER_DATA, false, NicknameRanks.class.getClassLoader());
            return new NicknameRanks(data.getMethod("getOrCreate", Player.class), data.getMethod("getNick"));
        } catch (ReflectiveOperationException | LinkageError error) {
            LogUtils.getLogger().warn("Could not initialize FTB Essentials nickname formatting", error);
            return null;
        }
    }

    Component format(ServerPlayer player, Component display) {
        if (!bareNickname(display, nickname(player))) return display;
        var luckPerms = ProgressionServer.api();
        var user = luckPerms == null ? null : luckPerms.getUserManager().getUser(player.getUUID());
        return user == null ? display : prepend(display, user.getCachedData().getMetaData().getPrefix());
    }

    static boolean bareNickname(Component display, String nickname) {
        return !nickname.isEmpty() && display.getString().equals(nickname);
    }

    private String nickname(ServerPlayer player) {
        try {
            var data = (Optional<?>) getData.invoke(null, player);
            return data.isEmpty() ? "" : (String) getNick.invoke(data.get());
        } catch (ReflectiveOperationException | LinkageError error) {
            if (!warned) LogUtils.getLogger().warn("Could not read the FTB Essentials nickname", error);
            warned = true;
            return "";
        }
    }

    static Component prepend(Component display, String prefix) {
        if (prefix == null || prefix.isBlank()) return display;
        Component label = MINI_MESSAGE.stripTags(prefix).equals(prefix)
                ? legacy(prefix) : fromAdventure(MINI_MESSAGE.deserialize(prefix));
        String visible = label.getString();
        if (visible.isBlank()) return display;
        var result = Component.empty().append(label);
        if (!Character.isWhitespace(visible.codePointBefore(visible.length()))) result.append(" ");
        return result.append(display);
    }

    private static MutableComponent legacy(String input) {
        var result = Component.empty();
        var matcher = LEGACY.matcher(input);
        var style = Style.EMPTY;
        int start = 0;
        while (matcher.find()) {
            if (start < matcher.start()) result.append(Component.literal(input.substring(start, matcher.start())).setStyle(style));
            String code = matcher.group();
            if (code.length() > 2) {
                String hex = code.substring(2).replace("&", "").replace("§", "");
                style = Style.EMPTY.withColor(Integer.parseInt(hex, 16));
            } else {
                ChatFormatting format = ChatFormatting.getByCode(code.charAt(1));
                style = format == ChatFormatting.RESET ? Style.EMPTY : style.applyLegacyFormat(format);
            }
            start = matcher.end();
        }
        return result.append(Component.literal(input.substring(start)).setStyle(style));
    }

    private static MutableComponent fromAdventure(net.kyori.adventure.text.Component source) {
        var style = Style.EMPTY.withBold(decoration(source, TextDecoration.BOLD))
                .withItalic(decoration(source, TextDecoration.ITALIC))
                .withUnderlined(decoration(source, TextDecoration.UNDERLINED))
                .withStrikethrough(decoration(source, TextDecoration.STRIKETHROUGH))
                .withObfuscated(decoration(source, TextDecoration.OBFUSCATED));
        if (source.color() != null) style = style.withColor(source.color().value());
        var result = Component.literal(source instanceof TextComponent text ? text.content() : "").setStyle(style);
        for (var child : source.children()) result.append(fromAdventure(child));
        return result;
    }

    private static Boolean decoration(net.kyori.adventure.text.Component source, TextDecoration type) {
        return switch (source.decoration(type)) {
            case TRUE -> Boolean.TRUE;
            case FALSE -> Boolean.FALSE;
            case NOT_SET -> null;
        };
    }
}
