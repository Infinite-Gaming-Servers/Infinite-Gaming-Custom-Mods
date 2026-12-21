package com.infinitegamingservers.prism;

import java.util.EnumSet;
import java.util.Locale;
import java.util.UUID;

/** Strict read-only lookup selectors. Rollback keeps its separate positional grammar. */
record LookupSelectors(String player, String action, int radius, int minutes) {
    private enum Key { P, A, R, SINCE }

    static LookupSelectors parse(String input) {
        if (input == null || input.isBlank() || input.length() > 256) {
            throw new IllegalArgumentException("Supply at least one selector, up to 256 characters.");
        }
        String player = null;
        String action = null;
        int radius = 16;
        int minutes = 60;
        EnumSet<Key> used = EnumSet.noneOf(Key.class);
        for (String part : input.strip().split("\\s+")) {
            int colon = part.indexOf(':');
            if (colon <= 0 || colon == part.length() - 1) throw invalid();
            Key key;
            try {
                key = Key.valueOf(part.substring(0, colon).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException unknown) {
                throw invalid();
            }
            if (!used.add(key)) throw new IllegalArgumentException("A selector may only be used once.");
            String value = part.substring(colon + 1);
            switch (key) {
                case P -> {
                    if (!value.matches("[A-Za-z0-9_]{1,16}")
                            && !value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
                        throw new IllegalArgumentException("p: expects a Minecraft username or UUID.");
                    }
                    player = value.length() != 36 ? value : UUID.fromString(value).toString();
                }
                case A -> {
                    action = value.toUpperCase(Locale.ROOT);
                    if (!switch (action) {
                        case "PLACE", "BREAK", "CHANGE", "ROLLBACK", "RESTORE" -> true;
                        default -> false;
                    }) throw new IllegalArgumentException("a: expects place, break, change, rollback, or restore.");
                }
                case R -> {
                    if (!value.matches("[1-9][0-9]{0,2}")) throw invalid();
                    radius = Integer.parseInt(value);
                    if (radius > 128) throw new IllegalArgumentException("r: must be between 1 and 128 blocks.");
                }
                case SINCE -> {
                    if (!value.matches("[1-9][0-9]{0,4}[mhdMHD]")) throw invalid();
                    int amount = Integer.parseInt(value.substring(0, value.length() - 1));
                    int multiplier = switch (Character.toLowerCase(value.charAt(value.length() - 1))) {
                        case 'd' -> 1440;
                        case 'h' -> 60;
                        default -> 1;
                    };
                    minutes = amount * multiplier;
                    if (minutes > 10080) throw new IllegalArgumentException("since: cannot exceed 7 days.");
                }
            }
        }
        return new LookupSelectors(player, action, radius, minutes);
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Use p:<player>, a:<action>, r:<blocks>, or since:<number><m|h|d>.");
    }
}
