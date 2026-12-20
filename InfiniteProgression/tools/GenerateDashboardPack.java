package com.infinitegamingservers.progression;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

import static com.infinitegamingservers.progression.DashboardLayout.*;
import static com.infinitegamingservers.progression.RankHomeLayout.*;

public final class GenerateDashboardPack {
    private static final int SCALE = 3;
    private static final int DESCENDER_PAD = 3;
    private static final String DIRECTORY = "assets/infinite_progression";
    private static final String GUI = "infinite_progression:gui/dashboard/";
    private final List<String> providers = new ArrayList<>();
    private final List<String> metrics = new ArrayList<>();
    private final List<String> insignias = new ArrayList<>();
    private final Path textures;
    private final Font regular;
    private final Font semibold;

    private GenerateDashboardPack(Path output, Path fonts) throws Exception {
        textures = output.resolve(DIRECTORY + "/textures/gui/dashboard");
        Files.createDirectories(textures);
        regular = Font.createFont(Font.TRUETYPE_FONT, fonts.resolve("Inter-Regular.ttf").toFile());
        semibold = Font.createFont(Font.TRUETYPE_FONT, fonts.resolve("Inter-SemiBold.ttf").toFile());
    }

    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]), output = Path.of(args[1]), resources = Path.of(args[2]);
        new GenerateDashboardPack(output, Path.of(args[3])).generate(input, output, resources);
    }

    private void generate(Path input, Path output, Path resources) throws Exception {
        var spacing = new ArrayList<String>();
        for (int i = -255; i <= 255; i++) spacing.add(quoted(0xE200 + i) + ":" + i);
        providers.add("{\"type\":\"space\",\"advances\":{" + String.join(",", spacing) + "}}");
        BufferedImage logo = ImageIO.read(input.resolve(DIRECTORY + "/textures/gui/branding/igs_emblem.png").toFile());
        BufferedImage refresh = ImageIO.read(input.resolve(DIRECTORY + "/textures/gui/icons/refresh.png").toFile());
        for (Page page : Page.values()) backdrop(page, logo, refresh);
        for (TextSize size : TextSize.values()) alphabet(size);
        for (Art pose : Art.values()) halo(pose);
        registerInsignias(input.resolve("assets"));

        for (int pixels = 1; pixels <= BAR_SLICE; pixels++) {
            var strip = image(pixels * SCALE, (BAR_HEIGHT - 2) * SCALE);
            var g = graphics(strip);
            g.setPaint(new GradientPaint(0, 0, new Color(0x78D9E6), 0, strip.getHeight(), new Color(0x4EB9CF)));
            g.fillRect(0, 0, strip.getWidth(), strip.getHeight());
            g.dispose();
            bitmap(strip, "fill_" + pixels, BAR_HEIGHT - 2, BAR_Y + 1, 0xE400 + pixels);
        }
        for (int row = 0; row < RANKS_PER_PAGE; row++) rankPlate(row);
        for (boolean next : new boolean[]{false, true}) {
            for (boolean enabled : new boolean[]{false, true}) pagerButton(next, enabled);
        }
        save(image(16, 16), "click_target");
        var mask = image(16, 16);
        var g = mask.createGraphics();
        g.setColor(new Color(BACKGROUND));
        g.fillRect(0, 0, 16, 16);
        g.dispose();
        save(mask, "overview_mask");
        Path font = output.resolve(DIRECTORY + "/font/dashboard.json");
        Files.createDirectories(font.getParent());
        Files.writeString(font, "{\"providers\":[\n" + String.join(",\n", providers) + "\n]}\n");
        generateRankHome(font.resolveSibling("rank_home.json"), logo);
        Files.createDirectories(resources);
        Files.write(resources.resolve("dashboard-font-widths.txt"), metrics);
        Files.write(resources.resolve("dashboard-insignias.txt"), insignias);
    }

    private void generateRankHome(Path font, BufferedImage logo) throws Exception {
        providers.clear();
        List<String> spacing = new ArrayList<>();
        for (int i = -FRAME_WIDTH - 1; i <= 112; i++) {
            if (i != 0) spacing.add(quoted(0xE200 + i) + ":" + i);
        }
        providers.add("{\"type\":\"space\",\"advances\":{" + String.join(",", spacing) + "}}");

        for (Surface surface : Surface.values()) readerBackdrop(surface, logo);
        for (boolean enabled : new boolean[]{false, true}) {
            readerArrow(false, enabled);
            readerArrow(true, enabled);
        }

        for (int i = 0; i <= 100; i++) {
            var bar = image(200, 6);
            var g = graphics(bar);
            g.setColor(new Color(BORDER));
            g.fillRect(0, 0, 200, 6);
            if (i > 0) {
                g.setPaint(new GradientPaint(0, 0, new Color(0x407E93), 200, 0, new Color(ACCENT)));
                g.fillRect(0, 0, 2 * i, 6);
            }
            g.dispose();
            bitmap(bar, "home_progress_" + i, 3, 9, 0xE400 + i);
        }

        List<String> rows = new ArrayList<>();
        for (int row = 0; row < 6; row++) {
            var text = new StringBuilder("\"");
            for (int col = 0; col < 16; col++) {
                int index = row * 16 + col;
                text.append(escaped(index == 95 ? '→' : 32 + index));
            }
            rows.add(text.append('"').toString());
        }
        addBitmap("type_0", 12, 3, rows);
        for (int index = 0; index < insignias.size(); index++) {
            addBitmap("insignia_" + index, 9, 4, List.of(quoted(0xE780 + index)));
            addBitmap("insignia_" + index, ART_WIDTH, 5, List.of(quoted(ART_GLYPH + index)));
        }
        Files.writeString(font, "{\"providers\":[\n" + String.join(",\n", providers) + "\n]}\n");
    }

    private void readerBackdrop(Surface surface, BufferedImage logo) throws Exception {
        var backdrop = image(FRAME_WIDTH, FRAME_HEIGHT);
        var g = graphics(backdrop);
        g.translate(-FRAME_X, -FRAME_Y);
        g.setColor(new Color(BACKGROUND));
        g.fillRect(FRAME_X, FRAME_Y, FRAME_WIDTH, FRAME_HEIGHT);
        box(g, new Rect(FRAME_X, FRAME_Y, FRAME_WIDTH, FRAME_HEIGHT), BACKGROUND, BORDER, 6);

        g.drawImage(logo, 30, 13, 19, 19, null);
        label(g, "INFINITE GAMING SERVERS", 52, 18, 6.4f, ACCENT, true);
        label(g, "Playtime Progression", 52, 31, 10.1f, TEXT, true);
        line(g, 29, 39, 156, 39, BORDER);
        int textStart = BOOK_TEXT_X + INSET;
        if (surface.selectedTab >= 0) {
            int x = textStart;
            int[] widths = {HOME_WIDTH, RANKS_WIDTH, BENEFITS_WIDTH};
            for (int index = 0; index < widths.length; index++) {
                boolean selected = index == surface.selectedTab;
                box(g, new Rect(x, TAB_Y, widths[index], 11), selected ? 0x203642 : PANEL,
                        selected ? 0x477989 : BORDER, 4);
                x += widths[index] + TAB_GAP;
            }
        }
        if (surface == Surface.OVERVIEW) {
            panel(g, new Rect(textStart, 64, CARD_WIDTH, 49));
            panel(g, new Rect(textStart + CARD_WIDTH + CARD_GAP, 64, CARD_WIDTH, 49));
        } else {
            panel(g, new Rect(37, 64, 112, surface == Surface.HOME ? 74 : 69));
        }
        box(g, new Rect(textStart + CONTENT_WIDTH - REFRESH_WIDTH, 138, REFRESH_WIDTH, 12),
                0x203642, 0x477989, 4);
        line(g, 29, 153, 156, 153, BORDER);
        g.dispose();

        int glyphY = 5 + FRAME_Y - BOOK_TEXT_Y;
        String name = surface.name().toLowerCase(java.util.Locale.ROOT);
        bitmap(backdrop.getSubimage(FRAME_LEFT_WIDTH, 0, FRAME_WIDTH - FRAME_LEFT_WIDTH, FRAME_HEIGHT),
                "home_backdrop_" + name + "_right", FRAME_HEIGHT, glyphY, surface.rightGlyph());
        if (surface == Surface.HOME) {
            bitmap(backdrop.getSubimage(0, 0, FRAME_LEFT_WIDTH, FRAME_HEIGHT),
                    "home_backdrop_left", FRAME_HEIGHT, glyphY, FRAME_LEFT_GLYPH);
        }
    }

    private void readerArrow(boolean forward, boolean enabled) throws Exception {
        var sprite = image(ARROW_WIDTH * 2, ARROW_HEIGHT * 2);
        var g = graphics(sprite);
        g.scale(2, 2);
        box(g, new Rect(0, 0, ARROW_WIDTH, ARROW_HEIGHT), enabled ? ELEVATED : BACKGROUND,
                enabled ? BORDER : PANEL, 4);
        g.setColor(new Color(enabled ? ACCENT : LOCKED));
        int tip = forward ? 14 : 8;
        int tail = forward ? 9 : 13;
        g.drawLine(tail, 3, tip, 6);
        g.drawLine(tip, 6, tail, 9);
        g.dispose();
        int glyph = (forward ? NEXT_GLYPH : PREVIOUS_GLYPH) + (enabled ? 1 : 0);
        bitmap(sprite, "home_arrow_" + forward + "_" + enabled, ARROW_HEIGHT,
                5 + ARROW_Y - BOOK_TEXT_Y, glyph);
    }

    private void backdrop(Page page, BufferedImage logo, BufferedImage refresh) throws Exception {
        var canvas = image(WIDTH * SCALE, (HEIGHT + TOP_BLEED) * SCALE);
        var g = graphics(canvas);
        g.scale(SCALE, SCALE);
        g.translate(0, TOP_BLEED);
        box(g, new Rect(0, -TOP_BLEED, WIDTH, HEIGHT + TOP_BLEED), BACKGROUND, BORDER, 9);
        g.drawImage(logo, MARGIN, -2, 16, 16, null);
        label(g, "INFINITE GAMING SERVERS", MARGIN + 20, 9, 7, ACCENT, true);
        label(g, "Playtime Progression", MARGIN, 27, 13, TEXT, true);
        Rect refreshTarget = refreshButton();
        line(g, MARGIN, refreshTarget.bottom() - 1, headerRight() - 1, refreshTarget.bottom() - 1, BORDER);
        String[] tabs = {"Overview", "Ranks", "Benefits"};
        int active = switch (page) {
            case OVERVIEW, COMPLETE, PROGRESS -> 0;
            case JOURNEY, DETAILS -> 1;
            case BENEFITS, TEAM_USAGE -> 2;
        };
        for (int i = 0; i < tabs.length; i++) {
            button(g, tab(i), tabs[i], i == active, true);
        }
        box(g, refreshTarget, 0x203642, 0x477989, 5);
        int iconSize = refreshTarget.w() - 4;
        g.drawImage(refresh, refreshTarget.x() + 2, refreshTarget.y() + 2, iconSize, iconSize, null);
        switch (page) {
            case OVERVIEW -> {
                rankCard(g, CURRENT, "Current rank");
                rankCard(g, UPCOMING, "Next rank");
                footer(g, "Rank progress ›");
            }
            case COMPLETE -> {
                panel(g, BODY);
                label(g, "Maximum rank", 99, 64, 7.5f, MILESTONE, true);
                line(g, 90, 62, 90, 99, BORDER);
                label(g, "Claims", 99, CLAIM_ROW, 7.5f, SECONDARY, false);
                label(g, "Force loads", 99, FORCE_ROW, 7.5f, SECONDARY, false);
                footer(g, "Rank progress ›");
            }
            case JOURNEY -> panel(g, FULL_BODY);
            case BENEFITS -> {
                panel(g, BODY);
                label(g, "Rank allowances", 20, 63, 8, TEXT, true);
                line(g, 20, 77, RIGHT, 77, BORDER);
                label(g, "Claim limit", 20, 88, 7, SECONDARY, false);
                label(g, "Force-load limit", 20, 101, 7, SECONDARY, false);
                footer(g, "Team usage ›");
            }
            case DETAILS -> {
                panel(g, CURRENT.withHeight(FULL_BODY.h()));
                panel(g, UPCOMING.withHeight(FULL_BODY.h()));
                label(g, "Rank details", UPCOMING.x() + PAD, 63, 8, TEXT, true);
                line(g, UPCOMING.x() + PAD, 88, RIGHT, 88, BORDER);
                label(g, "Claims", UPCOMING.x() + PAD, 99, 7.5f, SECONDARY, false);
                label(g, "Force loads", UPCOMING.x() + PAD, 113, 7.5f, SECONDARY, false);
            }
            case PROGRESS -> {
                panel(g, FULL_BODY);
                label(g, "Rank progression", 20, 63, 8, TEXT, true);
                box(g, BAR, 0x273747, BORDER, 4);
                statPanels(g, 96, 25);
            }
            case TEAM_USAGE -> {
                panel(g, FULL_BODY);
                label(g, "Team usage", 20, 65, 8, TEXT, true);
                label(g, "Used / limit", RIGHT - 44, 65, 7, SECONDARY, false);
                line(g, 20, 70, RIGHT, 70, BORDER);
                label(g, "Claimed chunks", 20, 83, 7.5f, SECONDARY, false);
                label(g, "Force-loaded chunks", 20, 97, 7.5f, SECONDARY, false);
                line(g, 20, 103, RIGHT, 103, BORDER);
            }
        }
        g.dispose();
        for (int i = 0; i < TILE_COLUMNS * TILE_ROWS; i++) {
            int x = i % TILE_COLUMNS * TILE_WIDTH * SCALE, y = i / TILE_COLUMNS * TILE_HEIGHT * SCALE;
            var tile = canvas.getSubimage(x, y, TILE_WIDTH * SCALE, TILE_HEIGHT * SCALE);
            bitmap(tile, "page_" + page.ordinal() + "_" + i, TILE_HEIGHT,
                    i / TILE_COLUMNS * TILE_HEIGHT - TOP_BLEED, DashboardLayout.backdrop(page, i));
        }
    }

    private void rankCard(Graphics2D g, Rect card, String title) {
        panel(g, card);
        label(g, title, card.x() + 6, 61, 7.5f, SECONDARY, true);
        line(g, card.x() + 6, 85, card.right() - 6, 85, BORDER);
        label(g, "Claims", card.x() + 6, CLAIM_ROW, 7, SECONDARY, false);
        label(g, "Force load", card.x() + 5, FORCE_ROW, 7, SECONDARY, false);
    }

    private void footer(Graphics2D g, String title) {
        box(g, FOOTER, ELEVATED, BORDER, 5);
        label(g, title, FOOTER.x() + PAD, FOOTER_BASELINE, 7.5f, ACCENT, true);
    }

    private static void statPanels(Graphics2D g, int top, int height) {
        for (int i = 0; i < 2; i++) {
            box(g, statPanel(i, top, height), ELEVATED, ELEVATED, 5);
        }
    }

    private void rankPlate(int row) throws Exception {
        var rect = rankRow(row);
        for (boolean current : new boolean[]{false, true}) {
            var image = image(rect.w() * SCALE, rect.h() * SCALE);
            var g = graphics(image);
            g.scale(SCALE, SCALE);
            box(g, new Rect(0, 0, rect.w(), rect.h()), current ? 0x203642 : ELEVATED, current ? ACCENT : BORDER, 5);
            g.dispose();
            int half = rect.w() / 2 * SCALE;
            for (int i = 0; i < 2; i++) {
                var tile = image.getSubimage(i * half, 0, half, image.getHeight());
                bitmap(tile, "row_" + row + "_" + current + "_" + i, rect.h(), rect.y(), rowTile(row, current, i));
            }
        }
    }

    private void pagerButton(boolean next, boolean enabled) throws Exception {
        var target = slots(1, next ? NEXT_COLUMN : PREVIOUS_COLUMN, 1);
        var image = image(target.w() * SCALE, target.h() * SCALE);
        var g = graphics(image);
        g.scale(SCALE, SCALE);
        button(g, new Rect(0, 0, target.w(), target.h()), next ? "›" : "‹", false, enabled);
        g.dispose();
        bitmap(image, "pager_" + next + "_" + enabled, target.h(), target.y(), pager(next, enabled));
    }

    private void registerInsignias(Path assets) throws Exception {
        try (var paths = Files.walk(assets, 7)) {
            for (Path path : paths.filter(Files::isRegularFile).sorted().toList()) {
                String asset = assets.relativize(path).toString().replace('\\', '/');
                if (!asset.matches("[a-z0-9_.-]+/textures/gui/ranks/[a-z0-9_./-]+\\.png")) continue;
                int index = insignias.size();
                if (index >= 128) throw new IllegalArgumentException("At most 128 rank insignias can be registered");
                BufferedImage source = ImageIO.read(path.toFile());
                var art = normalize(source);
                if (art == null) continue;
                insignias.add(asset.replaceFirst("/", ":"));
                String name = "insignia_" + index;
                save(art, name);
                for (Art pose : Art.values()) {
                    addBitmap(name, pose.size, pose.y, List.of(quoted(pose.glyph(index))));
                }
            }
        }
    }

    private static BufferedImage normalize(BufferedImage source) {
        if (source == null) return null;
        int x0 = source.getWidth(), y0 = source.getHeight(), x1 = 0, y1 = 0;
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                if ((source.getRGB(x, y) >>> 24) <= 8) continue;
                x0 = Math.min(x0, x);
                x1 = Math.max(x1, x + 1);
                y0 = Math.min(y0, y);
                y1 = Math.max(y1, y + 1);
            }
        }
        if (x1 <= x0 || y1 <= y0) return null;
        int size = 120;
        var result = image(size, size);
        double ratio = (size - 12.0) / Math.max(x1 - x0, y1 - y0);
        int w = (int) Math.round((x1 - x0) * ratio), h = (int) Math.round((y1 - y0) * ratio);
        int dx = (size - w) / 2, dy = (size - h) / 2;
        var g = graphics(result);
        g.drawImage(source, dx, dy, dx + w, dy + h, x0, y0, x1, y1, null);
        g.dispose();
        result.setRGB(size - 1, size - 1, 0x01FFFFFF);
        return result;
    }

    private void halo(Art pose) throws Exception {
        if (pose.name().startsWith("ROW")) return;
        int n = pose.size * SCALE;
        var image = image(n, n);
        var g = graphics(image);
        g.setPaint(new RadialGradientPaint(n / 2f, n / 2f, n / 2f,
                new float[]{0f, 0.45f, 1f}, new Color[]{new Color(255, 255, 255, 48),
                new Color(255, 255, 255, 25), new Color(255, 255, 255, 0)}));
        g.fillRect(0, 0, n, n);
        g.dispose();
        bitmap(image, "halo_" + pose.ordinal(), pose.size, pose.y, pose.halo());
    }

    private void alphabet(TextSize size) throws Exception {
        int width = 16 * SCALE;
        int logicalHeight = size.height + DESCENDER_PAD;
        int height = logicalHeight * SCALE;
        var advances = new ArrayList<String>();
        var image = image(width * 16, height * 6);
        var g = graphics(image);
        g.setFont((size == TextSize.SMALL ? regular : semibold).deriveFont(size.points * SCALE));
        g.setColor(Color.WHITE);
        for (int i = 0; i < 96; i++) {
            int x = i % 16 * width, y = i / 16 * height;
            String letter = i == 95 ? "→" : Character.toString(i + 32);
            var cell = (Graphics2D) g.create(x, y, width, height);
            int advance = Math.max(2, Math.min(17, (int) Math.round((double) g.getFontMetrics().stringWidth(letter) / SCALE) + 1));
            int right = (advance - 1) * SCALE;
            advances.add(Integer.toString(advance));
            cell.clipRect(0, 0, right, height);
            cell.drawString(letter, 0, (size.height - 2) * SCALE);
            cell.dispose();
            image.setRGB(x + right - 1, y + height - 1, 0x01FFFFFF);
        }
        g.dispose();
        metrics.add(String.join(",", advances));
        String file = "type_" + size.ordinal();
        save(image, file);
        for (int baseline : baselines(size)) {
            var rows = new ArrayList<String>();
            for (int row = 0; row < 6; row++) {
                var text = new StringBuilder("\"");
                for (int col = 0; col < 16; col++) text.append(escaped(size.glyph(baseline) + row * 16 + col));
                rows.add(text.append('"').toString());
            }
            addBitmap(file, logicalHeight, baseline - size.height + 2, rows);
        }
    }

    private void bitmap(BufferedImage image, String name, int height, int y, int point) throws Exception {
        int x = image.getWidth() - 1, end = image.getHeight() - 1;
        image.setRGB(x, end, image.getRGB(x, end) | 0x01000000);
        save(image, name);
        addBitmap(name, height, y, List.of(quoted(point)));
    }

    private void addBitmap(String name, int height, int y, List<String> rows) {
        providers.add("{\"type\":\"bitmap\",\"file\":\"" + GUI + name + ".png\",\"height\":" + height
                + ",\"ascent\":" + (12 - y) + ",\"chars\":[" + String.join(",", rows) + "]}");
    }

    private void save(BufferedImage image, String name) throws Exception {
        ImageIO.write(image, "png", textures.resolve(name + ".png").toFile());
    }

    private static BufferedImage image(int w, int h) { return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); }

    private static Graphics2D graphics(BufferedImage image) {
        var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }

    private static String quoted(int point) { return "\"" + escaped(point) + "\""; }

    private static String escaped(int point) {
        var value = new StringBuilder();
        for (char unit : Character.toChars(point)) value.append(String.format("\\u%04x", (int) unit));
        return value.toString();
    }

    private static void panel(Graphics2D g, Rect rect) { box(g, rect, PANEL, BORDER, 7); }

    private static void box(Graphics2D g, Rect rect, int fill, int border, int radius) {
        g.setColor(new Color(fill));
        g.fillRoundRect(rect.x(), rect.y(), rect.w() - 1, rect.h() - 1, radius, radius);
        g.setColor(new Color(border));
        g.drawRoundRect(rect.x(), rect.y(), rect.w() - 1, rect.h() - 1, radius, radius);
    }

    private static void line(Graphics2D g, int x, int y, int toX, int toY, int rgb) {
        g.setColor(new Color(rgb));
        g.drawLine(x, y, toX, toY);
    }

    private void label(Graphics2D g, String value, int x, int y, float size, int rgb, boolean bold) {
        g.setFont((bold ? semibold : regular).deriveFont(size));
        g.setColor(new Color(rgb));
        g.drawString(value, x, y);
    }

    private void button(Graphics2D g, Rect rect, String text, boolean selected, boolean enabled) {
        box(g, rect, selected ? 0x203642 : ELEVATED, selected ? 0x477989 : BORDER, 5);
        float size = rect.w() <= 16 ? 12 : 6.65f;
        g.setFont((selected ? semibold : regular).deriveFont(size));
        int x = rect.centerX() - g.getFontMetrics().stringWidth(text) / 2;
        label(g, text, x, rect.y() + 11, size, enabled ? selected ? TEXT : SECONDARY : MUTED, selected);
    }
}
