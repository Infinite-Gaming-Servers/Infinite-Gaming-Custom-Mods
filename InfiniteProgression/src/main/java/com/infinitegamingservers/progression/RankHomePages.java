package com.infinitegamingservers.progression;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import static com.infinitegamingservers.progression.DashboardLayout.*;
import static com.infinitegamingservers.progression.RankHomeLayout.*;

final class RankHomePages {
    private static final ResourceLocation FONT = ResourceLocation.tryParse("infinite_progression:rank_home");
    static final int OVERVIEW = 0, RANKS = 4;
    private static final int BENEFITS = 1, PROGRESS = 2, USAGE = 3;
    private static final int RANKS_PER_SHEET = 3;
    private final ProgressionServer.Dashboard data;
    private final int firstPage;
    private final int pageCount;
    private final int detailIndex;
    private final boolean skinArrows;

    private RankHomePages(ProgressionServer.Dashboard data, int requestedPage, String detail, boolean skinArrows) {
        this.data = data;
        this.skinArrows = skinArrows;
        if (data == null) {
            firstPage = 0;
            pageCount = 1;
            detailIndex = -1;
            return;
        }
        detailIndex = findRank(detail);
        int regularPages = RANKS + (data.ranks().size() + RANKS_PER_SHEET - 1) / RANKS_PER_SHEET;
        pageCount = detailIndex >= 0 ? regularPages + 1 : regularPages;
        firstPage = detailIndex >= 0 ? regularPages : Math.max(OVERVIEW, Math.min(requestedPage, regularPages - 1));
    }

    static List<Component> create(ProgressionServer.Dashboard data, int page, String detail, boolean skinArrows) {
        var reader = new RankHomePages(data, page, detail, skinArrows);
        return reader.build(page, detail);
    }

    static int firstPage(DashboardLayout.View view) {
        return switch (view) {
            case JOURNEY -> RANKS;
            case BENEFITS -> BENEFITS;
            default -> OVERVIEW;
        };
    }

    private int findRank(String id) {
        for (int index = 0; id != null && index < data.ranks().size(); index++) {
            if (rank(index).id().equals(id)) return index;
        }
        return -1;
    }

    private List<Component> build(int requestedPage, String detail) {
        if (data == null) {
            return List.of(new Page(requestedPage, Surface.UNAVAILABLE, detail).line("Progression unavailable", TEXT)
                    .line("Try refreshing shortly.", SECONDARY).finish());
        }
        List<Component> pages = new ArrayList<>();
        pages.add(overview());
        pages.add(benefits());
        pages.add(progress());
        pages.add(usage());
        for (int index = 0; index < data.ranks().size(); index += RANKS_PER_SHEET) {
            pages.add(ranks(index));
        }
        if (detailIndex >= 0) pages.add(details(detailIndex));
        // The regular reader always opens at physical page one. Keep the selected
        // logical page there and resolve links against this reading order.
        Collections.rotate(pages, -firstPage);
        return pages;
    }

    private Component overview() {
        boolean complete = complete();
        int current = data.current();
        var page = new Page(OVERVIEW, complete ? Surface.HOME : Surface.OVERVIEW, null);
        if (complete) {
            page.line("Final rank achieved", ACCENT);
            page.line(rank(current, null));
            page.line(position(current), SECONDARY);
            page.line("Progression complete", POSITIVE).line();
        } else {
            int next = current + 1;
            page.line(cardPair(cardText("Current", ACCENT), cardText("Next rank", MILESTONE)));
            page.line(cardPair(cardArt(current), cardArt(next))).line();
            page.line(cardPair(cardName(current), cardName(next)));
            page.line(cardPair(cardText("Rank " + (current + 1), SECONDARY), cardText("Rank " + (next + 1), SECONDARY)));
        }
        page.line().line("Total playtime", SECONDARY).line(DashboardGlyphs.duration(data.ticks(), false), TEXT);
        page.footerLink("Progress", PROGRESS);
        return page.finish();
    }

    private static Component cardPair(Component current, Component next) {
        return Component.empty().append(current).append(spacer(CARD_GAP)).append(next);
    }

    private static MutableComponent cardText(String label, int color) {
        String value = fit(label, CARD_WIDTH);
        return centered(text(value, color), width(value), CARD_WIDTH);
    }

    private Component cardName(int index) {
        var rank = rank(index);
        return cardText(rank.name(), data.limits().get(index).color()).withStyle(style -> style.withHoverEvent(
                new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(rank.name()))));
    }

    private Component cardArt(int index) {
        int insignia = DashboardGlyphs.insigniaIndex(rank(index));
        if (insignia < 0) return spacer(CARD_WIDTH);
        return centered(glyph(ART_GLYPH + insignia), ART_WIDTH + 1, CARD_WIDTH);
    }

    private Component progress() {
        var page = new Page(PROGRESS, Surface.HOME, null);
        page.line(complete() ? "Progression complete" : "Rank progression", ACCENT);
        int step = (int) Math.floor(viewFraction(data.progress().fraction()) * 100);
        page.line(glyph(0xE400 + step));
        if (complete()) {
            page.line(rank(data.current(), null));
            page.line("Final milestone", SECONDARY);
            page.line(DashboardGlyphs.milestone(rank(data.current())), MILESTONE);
            page.line("Total playtime", SECONDARY);
            page.line(DashboardGlyphs.hours(data.ticks()), TEXT);
        } else {
            page.line(columns("Progress", DashboardGlyphs.percentage(data.progress().fraction()), ACCENT));
            page.line(columns("From", DashboardGlyphs.milestone(rank(data.current())), SECONDARY));
            page.line(columns("To", DashboardGlyphs.milestone(rank(data.current() + 1)), MILESTONE));
            page.line("Playtime remaining", SECONDARY);
            page.line(DashboardGlyphs.duration(data.progress().remaining(), true), TEXT);
            String state = data.pending() ? "Syncing promotion" : data.automatic()
                    ? "Automatic promotion" : DashboardGlyphs.hours(data.ticks());
            page.line(state, SECONDARY);
        }
        return page.finish();
    }

    private Component benefits() {
        var page = new Page(BENEFITS, Surface.BENEFITS, null);
        page.line("Rank allowances", ACCENT);
        page.line("Claim limit", SECONDARY);
        allowance(page, LuckPermsRanks.Limit::claims);
        page.line("Force-load limit", SECONDARY);
        allowance(page, LuckPermsRanks.Limit::forceLoads);
        page.footerLink("Chunk usage", USAGE);
        return page.finish();
    }

    private void allowance(Page page, ToIntFunction<LuckPermsRanks.Limit> value) {
        int current = value.applyAsInt(data.limits().get(data.current()));
        if (current < 0) {
            int live = value.applyAsInt(new LuckPermsRanks.Limit(data.effective().claims(), data.effective().force(), 0));
            page.line(columns("Effective", ProgressionServer.limit(live), TEXT)).line();
        } else if (complete()) {
            page.line(columns("Unlocked", Integer.toString(current), TEXT)).line();
        } else {
            int next = value.applyAsInt(data.limits().get(data.current() + 1));
            if (next < 0) {
                page.line(columns("Current", Integer.toString(current), TEXT)).line();
                return;
            }
            long delta = (long) next - current;
            page.line(columns("Current", Integer.toString(current), TEXT));
            String suffix = delta == 0 ? "" : " (" + (delta > 0 ? "+" : "") + delta + ")";
            page.line(columns("Next", next + suffix, delta < 0 ? 0xEF6464 : delta > 0 ? POSITIVE : TEXT));
        }
    }

    private Component usage() {
        var page = new Page(USAGE, Surface.BENEFITS, null);
        page.line("Chunk usage", ACCENT);
        var snapshot = data.effective();
        if (snapshot.claims() < 0 || snapshot.force() < 0) {
            page.line("Usage unavailable", SECONDARY);
        } else {
            page.line("Claimed chunks", SECONDARY);
            page.line(snapshot.claimed() + " / " + snapshot.claims(), TEXT);
            page.line("Force-loaded chunks", SECONDARY);
            page.line(snapshot.forced() + " / " + snapshot.force(), TEXT);
        }
        page.footerLink("Benefits", BENEFITS);
        return page.finish();
    }

    private Component ranks(int start) {
        int here = RANKS + start / RANKS_PER_SHEET;
        var page = new Page(here, Surface.RANKS, null);
        int last = Math.min(start + RANKS_PER_SHEET, data.ranks().size());
        page.line("Ranks " + (start + 1) + "-" + last + " of " + data.ranks().size(), ACCENT);
        for (int index = start; index < last; index++) {
            page.line(rank(index, refreshAction(here, rank(index).id())));
            page.line(columns(DashboardGlyphs.status(data, index), DashboardGlyphs.milestone(rank(index)), SECONDARY));
        }
        var navigation = Component.empty();
        int navigationWidth = 0;
        if (start > 0) {
            navigation.append(pageLink("Prev", here - 1));
            navigationWidth = width("Prev");
        }
        if (last < data.ranks().size()) {
            if (start > 0) {
                navigation.append(spacer(8));
                navigationWidth += 8;
            }
            navigation.append(pageLink("Next", here + 1));
            navigationWidth += width("Next");
        }
        page.footer(navigation, navigationWidth);
        return page.finish();
    }

    private Component details(int index) {
        var page = new Page(pageCount - 1, Surface.RANKS, rank(index).id());
        var allowance = data.limits().get(index);
        page.line("Rank details", ACCENT).line(rank(index, null));
        page.line(columns(position(index), DashboardGlyphs.status(data, index), SECONDARY));
        page.line("Required playtime", SECONDARY).line(DashboardGlyphs.milestone(rank(index)), MILESTONE);
        page.line(columns("Claim limit", ProgressionServer.limit(allowance.claims()), TEXT));
        page.line(columns("Force-load limit", ProgressionServer.limit(allowance.forceLoads()), TEXT));
        page.footerLink("Rank list", RANKS + index / RANKS_PER_SHEET);
        return page.finish();
    }

    private RankTable.Rank rank(int index) { return data.ranks().get(index); }

    private boolean complete() { return data.current() == data.ranks().size() - 1; }

    private String position(int index) { return DashboardGlyphs.position(index, data.ranks().size()); }

    private Component rank(int index, ClickEvent action) {
        var rank = rank(index);
        int insignia = DashboardGlyphs.insigniaIndex(rank);
        var line = Component.empty();
        if (insignia >= 0) line.append(glyph(0xE780 + insignia)).append(spacer(3));
        String name = fit(rank.name(), CONTENT_WIDTH - (insignia >= 0 ? 13 : 0));
        line.append(text(name, data.limits().get(index).color()));
        return line.withStyle(style -> style.withClickEvent(action).withHoverEvent(
                new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(rank.name()))));
    }

    private static Component columns(String label, String number, int color) {
        String right = fit(number, 64);
        String left = fit(label, CONTENT_WIDTH - width(right) - 4);
        return text(left, SECONDARY).append(spacer(CONTENT_WIDTH - width(left) - width(right))).append(text(right, color));
    }

    private static String fit(String value, int room) {
        String plain = DashboardGlyphs.supported(value);
        if (width(plain) <= room) return plain;
        int remaining = room - width("...");
        int end = 0;
        while (end < plain.length() && (remaining -= DashboardGlyphs.smallAdvance(plain.charAt(end))) >= 0) end++;
        return end == 0 ? "" : plain.substring(0, end).stripTrailing() + "...";
    }

    private static int width(String value) {
        return value.chars().map(ch -> DashboardGlyphs.smallAdvance((char) ch)).sum();
    }

    private static MutableComponent text(String value, int color) {
        return Component.literal(value).withStyle(style -> style.withFont(FONT).withColor(color));
    }

    private static Component glyph(int code) { return text(Character.toString(code), 0xFFFFFF); }

    private static Component spacer(int width) { return width != 0 ? glyph(0xE200 + width) : Component.empty(); }

    private static MutableComponent centered(Component content, int contentWidth, int width) {
        int left = (width - contentWidth) / 2;
        return Component.empty().append(spacer(left)).append(content).append(spacer(width - contentWidth - left));
    }

    private MutableComponent pageLink(String title, int page) {
        return link(title, pageAction(page));
    }

    private ClickEvent pageAction(int page) {
        return new ClickEvent(ClickEvent.Action.CHANGE_PAGE, Integer.toString(bookPage(page) + 1));
    }

    private int bookPage(int page) { return Math.floorMod(page - firstPage, pageCount); }

    private static ClickEvent refreshAction(int page, String detail) {
        String command = detail == null ? "/progression refresh " + page : "/progression rankdetail " + detail;
        return new ClickEvent(ClickEvent.Action.RUN_COMMAND, command);
    }

    private static MutableComponent link(String title, ClickEvent click) {
        return text(title, ACCENT).withStyle(style -> style.withClickEvent(click));
    }

    private final class Page {
        private final MutableComponent body;
        private final ClickEvent refresh;
        private Component lowerLink = Component.empty();
        private int lowerLinkWidth;
        private int lines = 1;

        Page(int page, Surface surface, String detail) {
            refresh = refreshAction(page, detail);
            int position = bookPage(page);
            // The first glyph may exceed the book's line width. Return to the left
            // edge before adding the left tile, then position the page arrow skins.
            body = Component.empty().append(glyph(surface.rightGlyph()))
                    .append(spacer(-FRAME_WIDTH - 1)).append(glyph(FRAME_LEFT_GLYPH));
            if (skinArrows) {
                body.append(spacer(PREVIOUS_X - BOOK_TEXT_X - 1))
                        .append(glyph(PREVIOUS_GLYPH + (position > 0 ? 1 : 0)))
                        .append(spacer(NEXT_X - PREVIOUS_X - ARROW_WIDTH - 1))
                        .append(glyph(NEXT_GLYPH + (position < pageCount - 1 ? 1 : 0)));
            }
            line();
            var tabs = Component.empty();
            if (surface.selectedTab >= 0) {
                tabs.append(tab("Home", OVERVIEW, page, 0, surface, HOME_WIDTH)).append(spacer(TAB_GAP))
                        .append(tab("Ranks", RANKS, page, 1, surface, RANKS_WIDTH)).append(spacer(TAB_GAP))
                        .append(tab("Benefits", BENEFITS, page, 2, surface, BENEFITS_WIDTH));
            }
            line(tabs).line();
        }

        Page line() { return line(Component.empty()); }

        Page line(String value, int color) { return line(text(fit(value, CONTENT_WIDTH), color)); }

        Page line(Component content) {
            body.append("\n").append(spacer(INSET)).append(content);
            lines++;
            return this;
        }

        void footerLink(String title, int page) { footer(pageLink(title, page), width(title)); }

        void footer(Component content, int width) {
            lowerLink = content;
            lowerLinkWidth = width;
        }

        Component finish() {
            while (lines < 12) line();
            if (lines != 12) throw new IllegalStateException("Rank guide page exceeds its body height");
            String title = "Refresh";
            return line(Component.empty().append(lowerLink).append(spacer(CONTENT_WIDTH - REFRESH_WIDTH - lowerLinkWidth))
                    .append(centered(text(title, TEXT), width(title), REFRESH_WIDTH)
                            .withStyle(style -> style.withClickEvent(refresh)))).body;
        }

        private Component tab(String title, int target, int page, int index, Surface surface, int width) {
            var label = centered(text(title, index == surface.selectedTab ? TEXT : ACCENT), width(title), width);
            return target == page ? label : label.withStyle(style -> style.withClickEvent(pageAction(target)));
        }
    }
}
