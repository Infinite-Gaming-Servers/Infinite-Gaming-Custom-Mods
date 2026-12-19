package com.infinitecommunications.bridge.discord;

import java.util.Optional;
import java.util.regex.Pattern;

import com.infinitecommunications.bridge.config.BridgeConfig;
import com.infinitecommunications.bridge.i18n.Lang;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

public final class DiscordInvite {
    private static final Pattern INVITE_URL = Pattern.compile(
            "https://(?:discord\\.gg/|discord\\.com/invite/)[A-Za-z0-9_-]+/?");

    private DiscordInvite() {}

    public static boolean isInviteUrl(String url) {
        return INVITE_URL.matcher(url.strip()).matches();
    }

    public static Optional<Component> configuredLink() {
        String url = BridgeConfig.DISCORD_INVITE_URL.get().strip();
        if (!isInviteUrl(url)) {
            return Optional.empty();
        }
        Component link = Component.literal(url)
                .withStyle(ChatFormatting.AQUA, ChatFormatting.UNDERLINE)
                .withStyle(style -> style.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url)));
        return Optional.of(Component.empty().append(Lang.mc("discord.invite.label")).append(link));
    }
}
