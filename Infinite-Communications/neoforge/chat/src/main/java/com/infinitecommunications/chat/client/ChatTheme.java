package com.infinitecommunications.chat.client;

import com.infinitecommunications.chat.ChatConfig;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;

public final class ChatTheme {
    public static final ChatTheme DARK = palette("dark", "202329 15171C 2A2E36 F2F4FB B3BDCC A6BBFF 7CE1C5 36415B");
    public static final ChatTheme LIGHT = palette("light", "F8FAFF E9EEF8 FFFFFF 162541 52617B 214FB0 7C348D D3E1FF");
    public static final ChatTheme INFINITE_COMMUNICATIONS = new ChatTheme("infinite_communications", 0xFF172637, 0xFF122031, 0xFF0B1623, 0xFF2B4056, 0xFF486781, 0xFF21354B, 0xFF2B465D, 0x0DFFFFFF,
            0xFFE1EDF6, 0xFFA6BCCF, 0xFFF4FAFF, 0xFF72E2D3, 0xFF0B2628, 0xFFFF8C9E, 0x2995BEFF, 0xFF122031, 0xFFE1EDF6, 0xFF79E4A4, 0xFFB2AEFF,
            0xFF0B1623, 0xFF203249);

    public static final ChatTheme ATM10 = palette("atm10", "151D29 0B111C 202D3D FCF9ED B4C4D5 FFD05A 56E3FF 314359");
    public static final ChatTheme SOULREND = palette("soulrend", "1D1125 100A18 2D193B FAEFFF C9ACD9 FFA1BC D8A2FF 4B2352");
    public static final ChatTheme COBBLEVERSE = palette("cobbleverse", "103646 092637 164454 F5FDFF B8DBE7 80F2CE FFB58B 22586B");
    public static final ChatTheme CTE2 = palette("cte2", "30251E 1A1613 403227 FFF3D5 DAC5A7 FFC07D 96E9C6 55412D");
    public static final ChatTheme MIDNIGHT = palette("midnight", "101333 080B21 20254B EDEEFF B3BCE6 BCAAFF 71ECFC 353872");
    public static final ChatTheme GROVE = palette("grove", "112C23 081D16 1D3C31 E2FAE9 B1D5BC A2EF94 FFE197 2A503A");
    public static final ChatTheme EMBER = palette("ember", "2D1619 1B0F13 401E1B FFEDE0 E2B8AD FF9B80 FFD265 632B27");
    public static final ChatTheme BLOOM = palette("bloom", "FFF5FB F7E2F0 FFFFFF 44233F 715069 941B60 584098 EACBE5");
    public static final ChatTheme SPECTRUM = palette("spectrum", "17172D 221D3D 100F21 F4EEFF C3B8E2 FFB65A 71E4F3 47366C");
    public static final ChatTheme GLACIER = palette("glacier", "102632 132F3D 091B26 F1FCFF B8D7E3 70ECF7 A7BAFF 224E64");
    public static final ChatTheme MATCHA = palette("matcha", "EBF1E7 DBE8D8 F8FBF4 223529 4E6554 245E44 83512D C2DAC7");
    public static final ChatTheme NOIR = palette("noir", "171819 101112 222425 F7F4EC BFC2C0 EFD198 9FC1C6 404241");
    public static final ChatTheme OLED = palette("oled", "000000 08080B 101014 F5F5F7 B4B4C0 74A7FF 49E9BE 202940");
    public static final ChatTheme OLED_VIOLET = palette("oled_violet", "000000 0B0611 13101D FCFAFF CBC2DA BB8CFF F376CF 2C1B47");
    public static final ChatTheme OLED_CYAN = palette("oled_cyan", "000000 020B10 061218 F2FCFF ABC8D3 00E4FF 45FFA3 10313B");
    private static final ChatTheme[] PRESETS = { ATM10, SOULREND, COBBLEVERSE, CTE2,
            OLED, OLED_VIOLET, OLED_CYAN, INFINITE_COMMUNICATIONS, DARK, LIGHT, MIDNIGHT, GROVE, EMBER, BLOOM, SPECTRUM, GLACIER, MATCHA, NOIR };
    private static String saved;
    private static ChatTheme custom;

    public String label() {
        if (this == OLED) return "OLED Black";
        if (this == OLED_VIOLET) return "OLED Violet";
        if (this == OLED_CYAN) return "OLED Cyan";
        if (this == ATM10 || this == CTE2) return id.toUpperCase(java.util.Locale.ROOT);
        return this == INFINITE_COMMUNICATIONS ? "Infinite" : Character.toUpperCase(id.charAt(0)) + id.substring(1);
    }

    public int[] colors() {
        return new int[]{ground, rail, field, text, muted, accent, secondary, selected};
    }

    private static int mix(int a, int b, int percent) {
        int result = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int left = (a >>> shift) & 255;
            int right = (b >>> shift) & 255;
            result |= (left + (right - left) * percent / 100) << shift;
        }
        return result;
    }

    private static boolean bright(int color) {
        return 299 * ((color >> 16) & 255) + 587 * ((color >> 8) & 255) + 114 * (color & 255) > 145000;
    }

    private static int readableOn(int rgb) {
        double luminance = 0.2126 * linear(rgb >>> 16 & 255)
                + 0.7152 * linear(rgb >>> 8 & 255) + 0.0722 * linear(rgb & 255);
        return luminance >= 0.179 ? 0xFF000000 : 0xFFFFFFFF;
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    public int tabColor(com.infinitecommunications.chat.tabs.ChatTab.Kind kind) {
        return switch (kind) {
            case SERVER, TEAM -> online;
            case PRIVATE, CONVERSATION, CHANNEL -> secondary;
            case STAFF -> danger;
            case SYSTEM -> muted;
            case ALL, GLOBAL -> accent;
        };
    }

    public int historyBackground(int original) {
        int alpha = original >>> 24;
        // Darken the terrain behind text, but keep vanilla's fade and zero-opacity setting.
        int backdropAlpha = alpha + alpha * (255 - alpha) / 255;
        return (backdropAlpha << 24) | (mix(ground, 0xFF000000, isLight() ? 92 : 46) & 0xFFFFFF);
    }

    private static ChatTheme palette(String id, String hex) {
        String[] parts = hex.split(" ");
        int[] colors = new int[8];
        for (int i = 0; i < colors.length; i++) colors[i] = 0xFF000000 | Integer.parseInt(parts[i], 16);
        return palette(id, colors);
    }

    static ChatTheme palette(String id, int[] c) {
        boolean light = bright(c[0]);
        int ink = light ? 0xFF000000 : 0xFFFFFFFF;
        return new ChatTheme(id, c[0], c[1], c[2], mix(c[0], c[3], 15), mix(c[0], c[3], 32),
                mix(c[1], c[7], 55), c[7], light ? 0x10000000 : 0x10FFFFFF, c[3], c[4], mix(c[3], ink, 40),
                c[5], readableOn(c[5]), light ? 0xFFAD1842 : 0xFFFF859A,
                0x30000000 | (c[6] & 0xFFFFFF), c[1], c[3], light ? 0xFF09784B : 0xFF71DEA6,
                c[6], c[1], c[2]);
    }

    private static ChatTheme custom() {
        String value = ChatConfig.CUSTOM_COLORS.get();
        if (!value.equals(saved)) {
            custom = palette("custom", value);
            saved = value;
        }
        return custom;
    }

    public static ChatTheme[] values() {
        ChatTheme[] themes = java.util.Arrays.copyOf(PRESETS, PRESETS.length + 1);
        themes[PRESETS.length] = custom();
        return themes;
    }

    static void saveCustom(int[] colors) {
        var parts = new java.util.StringJoiner(" ");
        for (int color : colors) parts.add(String.format(java.util.Locale.ROOT, "%06X", color & 0xFFFFFF));
        ChatConfig.CUSTOM_COLORS.set(parts.toString());
        set(custom());
    }


    public final String id;
    /** Colonne des messages. */
    public final int ground;
    /** Colonnes des salons et des joueurs. */
    public final int rail;
    /** Zones de saisie. */
    public final int field;
    public final int line;
    public final int outline;
    public final int hover;
    public final int selected;
    public final int rowHover;
    public final int text;
    public final int muted;
    public final int strong;
    public final int accent;
    public final int onAccent;
    public final int danger;
    public final int mention;
    public final int pinBackground;
    public final int pinText;
    public final int online;
    /** Deuxieme couleur : le nom du joueur et celui du reseau. */
    public final int secondary;
    /** Barre des serveurs, tout a gauche. */
    public final int bar;
    public FormattedCharSequence adaptChat(FormattedCharSequence sequence) {
        return sink -> sequence.accept((position, style, codePoint) -> {
            if (codePoint >= 0x10000) {
                return sink.accept(position, style, codePoint);
            }
            Style textStyle = style.isBold() ? style.withBold(false).withFont(UiFont.bold().getFont()) : style;
            TextColor color = textStyle.getColor();
            // Explicit RGB colors include server-defined rank gradients.
            if (color == null || !color.serialize().startsWith("#")) {
                textStyle = adapt(textStyle);
            }
            return sink.accept(position, textStyle, codePoint);
        });
    }

    /** Fond de la zone de saisie des messages. */
    public final int composer;

    ChatTheme(String id, int ground, int rail, int field, int line, int outline, int hover, int selected, int rowHover, int text,
              int muted, int strong, int accent, int onAccent, int danger, int mention, int pinBackground, int pinText, int online, int secondary,
              int bar, int composer) {
        this.bar = bar;
        this.composer = composer;
        this.id = id;
        this.ground = ground;
        this.rail = rail;
        this.field = field;
        this.line = line;
        this.outline = outline;
        this.hover = hover;
        this.selected = selected;
        this.rowHover = rowHover;
        this.text = text;
        this.muted = muted;
        this.strong = strong;
        this.accent = accent;
        this.onAccent = onAccent;
        this.danger = danger;
        this.mention = mention;
        this.pinBackground = pinBackground;
        this.pinText = pinText;
        this.online = online;
        this.secondary = secondary;
    }

    /** Couleur montree dans le choix du theme. */
    public int swatch() {
        return this == INFINITE_COMMUNICATIONS ? secondary : ground;
    }

    public static ChatTheme current() {
        String id = ChatConfig.ROOMS_THEME.get();
        if ("custom".equals(id)) return custom();
        for (ChatTheme theme : PRESETS) {
            if (theme.id.equals(id)) {
                return theme;
            }
        }
        return INFINITE_COMMUNICATIONS;
    }

    public static void set(ChatTheme theme) {
        ChatConfig.ROOMS_THEME.set(theme.id);
        ChatConfig.SPEC.save();
    }

    public boolean isLight() {
        return bright(ground);
    }

    /**
     * Le texte d'un serveur porte ses propres couleurs, pensees pour un fond sombre : elles sont adaptees au fond du theme.
     * Les emojis (au-dela du plan de base) gardent leur blanc : Minecraft multiplie leurs couleurs par celle du texte.
     */
    public FormattedCharSequence adapt(FormattedCharSequence sequence) {
        return sink -> sequence.accept((position, style, codePoint) ->
                sink.accept(position, codePoint >= 0x10000 ? style : adapt(style.isBold() ? style.withBold(false).withFont(UiFont.bold().getFont()) : style), codePoint));
    }

    /** Fond d'un panneau pose sur le jeu : la couleur du theme, laissant deviner le jeu derriere. */
    public int panel(int color) {
        return (color & 0xFFFFFF) | (isLight() ? 0xE6000000 : 0xD4000000);
    }

    /** Voile pose sur le jeu derriere les panneaux. */
    public int scrim() {
        return isLight() ? 0x30FFFFFF : 0x48000000;
    }

    /** Ligne survolee ou choisie dans un panneau translucide : un voile, jamais un aplat opaque. */
    public int hoverWash() {
        return isLight() ? 0x0F000000 : 0x14FFFFFF;
    }

    public int selectWash() {
        return isLight() ? 0x1C000000 : 0x24FFFFFF;
    }

    /** Une couleur de grade, lisible sur le fond du theme. */
    public int adaptColor(int rgb) {
        TextColor color = adapt(Style.EMPTY.withColor(rgb)).getColor();
        return 0xFF000000 | (color == null ? rgb : color.getValue());
    }

    private Style adapt(Style style) {
        TextColor color = style.getColor();
        if (color == null) {
            return style;
        }
        int rgb = color.getValue();
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;
        double luminance = (0.2126 * red + 0.7152 * green + 0.0722 * blue) / 255;
        if (isLight() && luminance > 0.5) {
            return style.withColor(rgb == 0xFFFFFF ? text & 0xFFFFFF : (red * 45 / 100) << 16 | (green * 45 / 100) << 8 | (blue * 45 / 100));
        }
        if (!isLight() && luminance < 0.25) {
            return style.withColor(muted & 0xFFFFFF);
        }
        return style;
    }
}
