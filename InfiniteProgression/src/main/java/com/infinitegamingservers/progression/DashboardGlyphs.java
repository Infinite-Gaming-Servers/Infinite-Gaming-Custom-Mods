package com.infinitegamingservers.progression;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import static com.infinitegamingservers.progression.DashboardLayout.*;
import static com.infinitegamingservers.progression.DashboardLayout.TextSize.*;

final class DashboardGlyphs {
    private static final ResourceLocation FONT = ResourceLocation.tryParse(InfiniteProgression.ID + ":dashboard");
    private static final int SPACE_GLYPH = 0xE200;
    private static final int[][] ADVANCES = resourceLines("/dashboard-font-widths.txt").stream()
            .map(line -> Arrays.stream(line.split(",")).mapToInt(Integer::parseInt).toArray()).toArray(int[][]::new);
    private static final List<String> INSIGNIAS = resourceLines("/dashboard-insignias.txt");
    private static final Pattern COMBINING_MARK = Pattern.compile("\\p{M}");
    private static final Pattern UNSUPPORTED_GLYPH = Pattern.compile("[^ -~→]");
    private static final Art[] RANK_ART = {Art.ROW_1, Art.ROW_2, Art.ROW_3, Art.ROW_4};

    private final MutableComponent title = Component.empty();
    private int cursor = TITLE_X;

    static Component title(DashboardLayout.View view, int selection, ProgressionServer.Dashboard data) {
        var canvas = new DashboardGlyphs();
        boolean complete = data.current() == data.ranks().size() - 1;
        Page page = view == DashboardLayout.View.OVERVIEW && complete ? Page.COMPLETE : view.page;
        for (int tile = 0; tile < TILE_COLUMNS * TILE_ROWS; tile++) {
            canvas.glyph(tile % TILE_COLUMNS * TILE_WIDTH, backdrop(page, tile), TILE_WIDTH + 1, 0xFFFFFF);
        }
        if (view == DashboardLayout.View.JOURNEY) {
            int pages = pageCount(data.ranks().size());
            canvas.right(headerRight(), 9, SMALL, (selection + 1) + " / " + pages, SECONDARY, 41);
        } else if (!complete && (data.automatic() || data.pending())) {
            canvas.right(headerRight(), 9, SMALL, data.pending() ? "Promoting" : "Auto ranks", SECONDARY, 41);
        }
        if (view == DashboardLayout.View.JOURNEY || view == DashboardLayout.View.DETAILS) {
            canvas.glyph(slots(1, PREVIOUS_COLUMN, 1).x(), pager(false, selection > 0), 17, 0xFFFFFF);
            canvas.glyph(slots(1, NEXT_COLUMN, 1).x(), pager(true, selection < view.lastSelection(data.ranks().size())), 17, 0xFFFFFF);
        }
        switch (page) {
            case OVERVIEW -> canvas.overview(data);
            case COMPLETE -> canvas.complete(data);
            case JOURNEY -> canvas.journey(data, selection);
            case BENEFITS -> canvas.benefits(data);
            case DETAILS -> canvas.details(data, selection);
            case PROGRESS -> canvas.progress(data, complete);
            case TEAM_USAGE -> canvas.usage(data);
        }
        return canvas.title;
    }

    private void overview(ProgressionServer.Dashboard data) {
        int current = data.current(), next = current + 1;
        rankCard(CURRENT, data, current, null);
        rankCard(UPCOMING, data, next, data.limits().get(current));
        right(RIGHT, FOOTER_BASELINE, SMALL, percentage(viewFraction(data.progress().fraction())), ACCENT, 64);
    }

    private void complete(ProgressionServer.Dashboard data) {
        var rank = data.ranks().get(data.current());
        var limit = data.limits().get(data.current());
        insignia(rank, CURRENT.centerX() - Art.TROPHY.size / 2, Art.TROPHY, limit.color(), true);
        center(CURRENT.centerX(), 103, MEDIUM, rank.name(), limit.color(), CURRENT.w() - 2 * PAD);
        left(99, 77, SMALL, position(data.current(), data.ranks().size()), SECONDARY, 65);
        amount(RIGHT, CLAIM_ROW, limit.claims(), 23);
        amount(RIGHT, FORCE_ROW, limit.forceLoads(), 23);
        right(RIGHT, FOOTER_BASELINE, SMALL, "100%", MILESTONE, 64);
    }

    private void progress(ProgressionServer.Dashboard data, boolean complete) {
        int current = data.current();
        double fraction = complete ? 1 : viewFraction(data.progress().fraction());
        right(RIGHT, 65, LARGE, complete ? "100%" : percentage(fraction), complete ? MILESTONE : ACCENT, 64);
        if (complete) {
            left(BAR.x(), 74, MEDIUM, "Progression complete", MILESTONE, BAR.w());
        } else {
            rankRoute(data, current, current + 1);
        }
        drawProgress(fraction);
        left(BAR.x(), 93, SMALL, milestone(data.ranks().get(current)), SECONDARY, BAR.w() / 2 - 6);
        if (!complete) right(RIGHT, 93, SMALL, milestone(data.ranks().get(current + 1)), MILESTONE, BAR.w() / 2 - 6);
        playtimeStat(0, "Total playtime", data.ticks(), false);
        if (complete) {
            stat(1, 106, SMALL, "Status", SECONDARY);
            stat(1, 118, MEDIUM, "Complete", MILESTONE);
        } else {
            playtimeStat(1, "Remaining", data.progress().remaining(), true);
        }
    }

    private void rankCard(Rect card, ProgressionServer.Dashboard data, int index, LuckPermsRanks.Limit previous) {
        var rank = data.ranks().get(index);
        var limit = data.limits().get(index);
        int title = card.x() + 31;
        int titleWidth = card.right() - 5 - title;
        insignia(rank, card.x() + 4, Art.CARD, limit.color(), true);
        TextSize nameSize = width(supported(rank.name()), MEDIUM) <= titleWidth ? MEDIUM : SMALL;
        left(title, 73, nameSize, rank.name(), limit.color(), titleWidth);
        left(title, 82, SMALL, (index + 1) + " of " + data.ranks().size(), SECONDARY, titleWidth);
        int valueEdge = card.right() - 20;
        amount(valueEdge, CLAIM_ROW, limit.claims(), 23);
        amount(valueEdge, FORCE_ROW, limit.forceLoads(), 14);
        if (previous != null) {
            delta(card.right() - 4, CLAIM_ROW, limit.claims(), previous.claims(), 17);
            delta(card.right() - 4, FORCE_ROW, limit.forceLoads(), previous.forceLoads(), 17);
        }
    }

    private void rankRoute(ProgressionServer.Dashboard data, int from, int to) {
        int x = BAR.x(), y = 74;
        String arrow = " → ";
        int available = BAR.w() - width(arrow, MEDIUM);
        String next = data.ranks().get(to).name();
        int firstLimit = Math.max(available / 2, available - width(fit(next, MEDIUM, available), MEDIUM));
        int first = left(x, y, MEDIUM, data.ranks().get(from).name(), data.limits().get(from).color(), firstLimit);
        x += first;
        x += left(x, y, MEDIUM, arrow, SECONDARY, width(arrow, MEDIUM));
        left(x, y, MEDIUM, next, data.limits().get(to).color(), available - first);
    }

    private void drawProgress(double fraction) {
        int fill = fillPixels(fraction);
        for (int offset = 0; offset < fill; offset += BAR_SLICE) {
            int slice = Math.min(BAR_SLICE, fill - offset);
            glyph(BAR.x() + 1 + offset, 0xE400 + slice, slice + 1, 0xFFFFFF);
        }
    }

    private void playtimeStat(int column, String label, long ticks, boolean roundUp) {
        String time = duration(ticks, roundUp);
        if (time.endsWith("m") && time.contains("d") && width(time, MEDIUM) > statTextWidth()) {
            time = time.substring(0, time.lastIndexOf(' '));
        }
        stat(column, 106, SMALL, label, SECONDARY);
        stat(column, 118, MEDIUM, time, roundUp ? MILESTONE : TEXT);
    }

    private void stat(int column, int baseline, TextSize size, String value, int color) {
        left(statTextX(column), baseline, size, value, color, statTextWidth());
    }

    private void journey(ProgressionServer.Dashboard data, int selection) {
        int count = data.ranks().size();
        int start = selection * RANKS_PER_PAGE, end = Math.min(start + RANKS_PER_PAGE, count);
        for (int i = start; i < end; i++) {
            int row = i - start;
            int x = rankRow(row).x(), half = rankRow(row).w() / 2;
            int baseline = rankBaseline(row);
            boolean current = i == data.current();
            for (int tile = 0; tile < 2; tile++) {
                glyph(x + tile * half, rowTile(row, current, tile), half + 1, 0xFFFFFF);
            }
            var rank = data.ranks().get(i);
            int color = data.limits().get(i).color();
            insignia(rank, x + 3, RANK_ART[row], color, false);
            left(x + 18, baseline, SMALL, "#" + (i + 1), SECONDARY, 19);
            left(x + 37, baseline, SMALL, rank.name(), color, 47);
            metric(x + 119, baseline, SMALL, milestone(rank), SECONDARY, 33);
            right(x + 155, baseline, SMALL, i < data.current() ? "Earned" : status(data, i), statusColor(data, i), 34);
        }
    }

    private void details(ProgressionServer.Dashboard data, int index) {
        var rank = data.ranks().get(index);
        var limit = data.limits().get(index);
        if (!insignia(rank, CURRENT.centerX() - Art.DETAILS.size / 2, Art.DETAILS, limit.color(), true)) {
            center(CURRENT.centerX(), 82, SMALL, "No insignia", SECONDARY, CURRENT.w() - 2 * PAD);
        }
        amount(RIGHT, 99, limit.claims(), 24);
        amount(RIGHT, 113, limit.forceLoads(), 24);
        left(UPCOMING.x() + PAD, 74, SMALL, position(index, data.ranks().size()), SECONDARY, UPCOMING.w() - 2 * PAD);
        left(UPCOMING.x() + PAD, 83, SMALL, milestone(rank) + " required", MILESTONE, UPCOMING.w() - 2 * PAD);
        center(CURRENT.centerX(), 110, MEDIUM, rank.name(), limit.color(), CURRENT.w() - 2 * PAD);
        center(CURRENT.centerX(), 119, SMALL, status(data, index), statusColor(data, index), CURRENT.w() - 2 * PAD);
    }

    private void benefits(ProgressionServer.Dashboard data) {
        int current = data.current(), next = current + 1;
        var base = data.limits().get(current);
        var upcoming = next < data.ranks().size() ? data.limits().get(next) : null;
        int currentEdge = upcoming != null ? 86 : 112;
        int nextEdge = 112, deltaEdge = 138;
        right(currentEdge, 74, SMALL, "Current", base.color(), 28);
        if (upcoming != null) {
            right(nextEdge, 74, SMALL, "Next", upcoming.color(), 22);
            right(deltaEdge, 74, SMALL, "Diff.", SECONDARY, 22);
        }
        right(RIGHT, 74, SMALL, "Max", SECONDARY, 22);
        benefitRow(88, currentEdge, base.claims(), nextEdge, upcoming == null ? -1 : upcoming.claims(),
                deltaEdge, data.limits().stream().mapToInt(LuckPermsRanks.Limit::claims).max().orElse(-1), upcoming != null);
        benefitRow(101, currentEdge, base.forceLoads(), nextEdge, upcoming == null ? -1 : upcoming.forceLoads(),
                deltaEdge, data.limits().stream().mapToInt(LuckPermsRanks.Limit::forceLoads).max().orElse(-1), upcoming != null);
    }

    private void usage(ProgressionServer.Dashboard data) {
        int current = data.current(), next = current + 1;
        var actual = data.effective();
        teamUsage(83, actual.claimed(), actual.claims());
        teamUsage(97, actual.forced(), actual.force());
        if (next < data.ranks().size()) {
            left(20, 117, MEDIUM, "Next milestone", SECONDARY, 90);
            right(RIGHT, 117, MEDIUM, milestone(data.ranks().get(next)), MILESTONE, 59);
        } else {
            left(20, 117, MEDIUM, "Highest rank", MILESTONE, 80);
            right(RIGHT, 117, MEDIUM, milestone(data.ranks().get(current)), MILESTONE, 59);
        }
    }

    private void benefitRow(int y, int currentEdge, int current, int nextEdge, int upcoming,
                            int deltaEdge, int highest, boolean hasNext) {
        amount(currentEdge, y, current, 23);
        if (hasNext) {
            amount(nextEdge, y, upcoming, 23);
            delta(deltaEdge, y, upcoming, current, 23);
        }
        amount(RIGHT, y, highest, 23);
    }

    private void teamUsage(int y, int used, int limit) {
        String amount = limit < 0 ? "Unavailable" : number(used) + " / " + number(limit);
        right(RIGHT, y, MEDIUM, amount, limit < 0 ? SECONDARY : TEXT, 65);
    }

    private void amount(int edge, int y, int value, int limit) {
        if (value < 0) {
            right(edge, y, SMALL, "N/A", SECONDARY, limit);
            return;
        }
        metric(edge, y, MEDIUM, number(value), TEXT, limit);
    }

    private void delta(int edge, int y, int upcoming, int current, int limit) {
        if (upcoming < 0 || current < 0 || upcoming == current) return;
        long change = (long) upcoming - current;
        metric(edge, y, SMALL, (change > 0 ? "+" : "-") + number(Math.abs(change)),
                change > 0 ? POSITIVE : ERROR, limit);
    }

    private void metric(int edge, int y, TextSize size, String text, int color, int limit) {
        if (width(text, size) > limit && size != SMALL && width(text, SMALL) <= limit) {
            size = SMALL;
        }
        if (width(text, size) > limit) text = compact(text);
        right(edge, y, size, text, color, limit);
    }

    private static String compact(String text) {
        String digits = text.replace(",", "");
        boolean hours = digits.endsWith(" h");
        if (hours) digits = digits.substring(0, digits.length() - 2);
        boolean positive = digits.startsWith("+");
        long value = Long.parseLong(digits);
        long magnitude = Math.abs(value);
        String sign = positive ? "+" : value < 0 ? "-" : "";
        for (var unit : new long[]{1_000_000_000_000L, 1_000_000_000, 1_000_000, 1_000}) {
            if (magnitude < unit) continue;
            String suffix = switch ((int) Long.numberOfTrailingZeros(unit)) {
                case 12 -> "T";
                case 9 -> "B";
                case 6 -> "M";
                default -> "k";
            };
            return sign + Math.round((double) magnitude / unit) + suffix + (hours ? " h" : "");
        }
        return text;
    }

    private boolean insignia(RankTable.Rank rank, int x, Art pose, int color, boolean light) {
        int index = INSIGNIAS.indexOf(rank.texture());
        if (index < 0) return false;
        if (light) glyph(x, pose.halo(), pose.size + 1, color);
        glyph(x, pose.glyph(index), pose.size + 1, 0xFFFFFF);
        return true;
    }

    static String status(ProgressionServer.Dashboard data, int index) {
        if (index == data.current()) return "Current";
        if (index < data.current()) return "Completed";
        return index == data.current() + 1 ? "Next" : "Locked";
    }

    private static int statusColor(ProgressionServer.Dashboard data, int index) {
        if (index == data.current()) return ACCENT;
        if (index < data.current()) return POSITIVE;
        return index == data.current() + 1 ? MILESTONE : SECONDARY;
    }

    static String position(int index, int count) { return "Rank " + (index + 1) + " of " + count; }
    static String milestone(RankTable.Rank rank) { return number(rank.hours()) + " h"; }

    static String percentage(double fraction) {
        return String.format(Locale.US, "%.1f%%", fraction < 1 ? Math.min(99.9, fraction * 100) : 100);
    }

    private static String number(long n) { return String.format(Locale.US, "%,d", n); }

    static String duration(long ticks, boolean roundUp) {
        long minutes = roundUp && ticks > 0 ? 1 + (ticks - 1) / 1_200 : ticks / 1_200;
        long hours = minutes / 60;
        if (hours >= 24) {
            long rest = minutes % 60;
            return number(hours / 24) + "d " + hours % 24 + "h" + (rest == 0 ? "" : " " + rest + "m");
        }
        return hours == 0 ? minutes + "m" : hours + "h " + minutes % 60 + "m";
    }

    static String hours(long ticks) {
        long whole = ticks / RankTable.TICKS_PER_HOUR;
        long tenth = ticks % RankTable.TICKS_PER_HOUR / (RankTable.TICKS_PER_HOUR / 10);
        if (ticks > 0 && whole == 0 && tenth == 0) return "<0.1 hours";
        if (tenth != 0) return number(whole) + "." + tenth + " hours";
        return number(whole) + (whole == 1 ? " hour" : " hours");
    }

    private int left(int x, int baseline, TextSize size, String value, int color, int limit) {
        String plain = fit(value, size, limit);
        int width = width(plain, size);
        render(x, baseline, size, plain, color, width);
        return width;
    }

    private void right(int edge, int baseline, TextSize size, String value, int color, int limit) {
        String plain = fit(value, size, limit);
        int width = width(plain, size);
        render(edge - width, baseline, size, plain, color, width);
    }

    private void center(int x, int baseline, TextSize size, String value, int color, int limit) {
        String plain = fit(value, size, limit);
        int width = width(plain, size);
        render(x - width / 2, baseline, size, plain, color, width);
    }

    private void render(int x, int baseline, TextSize size, String plain, int color, int width) {
        if (plain.isEmpty()) return;
        int first = size.glyph(baseline);
        var codes = new StringBuilder();
        for (int i = 0; i < plain.length(); i++) {
            if (tighten(plain, i)) codes.appendCodePoint(SPACE_GLYPH - 1);
            codes.appendCodePoint(first + index(plain.charAt(i)));
        }
        segment(x, codes.toString(), width, color);
    }

    private static String fit(String value, TextSize size, int limit) {
        if (limit <= 0) return "";
        String plain = supported(value);
        if (width(plain, size) <= limit) return plain;
        int room = limit - width("...", size);
        int used = 0, end = 0;
        while (end < plain.length()) {
            int letter = advance(plain, end, size);
            if (used + letter > room) break;
            used += letter;
            end++;
        }
        return end == 0 ? "" : plain.substring(0, end).stripTrailing() + "...";
    }

    static String supported(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKD);
        return UNSUPPORTED_GLYPH.matcher(COMBINING_MARK.matcher(normalized).replaceAll("")).replaceAll("?");
    }

    private static int index(char ch) { return ch == '→' ? 95 : ch - 32; }

    static int smallAdvance(char ch) { return ADVANCES[TextSize.SMALL.ordinal()][index(ch)]; }

    static int insigniaIndex(RankTable.Rank rank) { return INSIGNIAS.indexOf(rank.texture()); }

    private static boolean tighten(String text, int i) {
        return i > 0 && text.charAt(i - 1) != ' ' && text.charAt(i) != ' ';
    }

    private static int advance(String text, int i, TextSize size) {
        return ADVANCES[size.ordinal()][index(text.charAt(i))] - (tighten(text, i) ? 1 : 0);
    }

    private static int width(String text, TextSize size) {
        int pixels = 0;
        for (int i = 0; i < text.length(); i++) pixels += advance(text, i, size);
        return pixels;
    }

    private static List<String> resourceLines(String name) {
        var input = Objects.requireNonNull(DashboardGlyphs.class.getResourceAsStream(name), name);
        try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            return reader.lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void glyph(int x, int code, int advance, int color) {
        segment(x, Character.toString(code), advance, color);
    }

    private void segment(int x, String glyphs, int advance, int color) {
        for (int offset = x - cursor; offset != 0;) {
            int step = Math.max(-255, Math.min(offset, 255));
            title.append(Component.literal(Character.toString(SPACE_GLYPH + step)).withStyle(style -> style.withFont(FONT)));
            offset -= step;
        }
        title.append(Component.literal(glyphs).withStyle(style -> style.withFont(FONT).withColor(color)));
        cursor = x + advance;
    }
}
