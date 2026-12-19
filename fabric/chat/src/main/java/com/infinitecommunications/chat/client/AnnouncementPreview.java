package com.infinitecommunications.chat.client;

import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.RegistryAccess;
import icchat.internal.kyori.adventure.text.minimessage.MiniMessage;
import icchat.internal.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import icchat.internal.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import icchat.internal.kyori.adventure.text.serializer.gson.GsonComponentSerializer;

public final class AnnouncementPreview {
    private AnnouncementPreview() {}

    private static final Pattern CODES = Pattern.compile(
            "(?i)[&§]x(?:[&§][0-9a-f]){6}|[&§]#[0-9a-f]{6}|[&§][0-9a-fk-or]");


    private static final MiniMessage MINI_MESSAGE = MiniMessage.builder()
            .tags(TagResolver.resolver(StandardTags.color(), StandardTags.decorations(), StandardTags.gradient(),
                    StandardTags.rainbow(), StandardTags.transition(), StandardTags.reset()))
            .build();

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

    // Older bridges can deliver the whole announcement as one legacy-colored literal.
    public static Component delivered(Component original) {
        String raw = original.getString();
        if (raw.indexOf('<') < 0) return original;
        String clean = CODES.matcher(raw).replaceAll("");
        if (!clean.startsWith("[Announcement] ") && !clean.startsWith("[Annonce] ")) return original;
        Component rendered = parse(raw);
        if (rendered.getString().equals(clean)) return original;
        return rendered;
    }


    static Component parse(String text) {
        if (text.isEmpty()) return Component.empty();
        try {
            var value = MINI_MESSAGE.deserialize(colors(text));
            String json = GsonComponentSerializer.gson().serialize(value);
            return Component.Serializer.fromJson(json, RegistryAccess.EMPTY);
        } catch (RuntimeException incomplete) {
            return Component.literal(text);
        }
    }
}
