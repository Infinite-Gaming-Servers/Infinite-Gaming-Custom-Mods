package com.infinitecommunications.chat.client;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public final class ThemeEditor extends Screen {
    private static final String[] LABELS = {"Background", "Sidebar", "Input", "Message", "Muted", "Accent", "Secondary", "Selection"};
    private static final int[] SHIFTS = {16, 8, 0};
    private final Screen parent;
    private final ChatTheme source = ChatTheme.current();
    private int[] colors = source.colors();
    private ChatTheme preview = ChatTheme.palette("custom", colors);
    private int selected;
    private int drag = -1;
    private int left, top, right, track, length;
    private EditBox hex;

    public ThemeEditor(Screen parent) {
        super(Component.literal("Theme editor"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        font = UiFont.get();
        left = Math.max(6, (width - 410) / 2);
        right = width - left;
        top = (height - 172) / 2;
        track = left + 115;
        length = right - track - 30;
        hex = new EditBox(font, right - 73, top + 80, 70, 16, Component.literal("Hex color"));
        hex.setMaxLength(7);
        hex.setFilter(value -> value.matches("#?[0-9a-fA-F]{0,6}"));
        hex.setResponder(value -> {
            if (valid(value)) {
                colors[selected] = 0xFF000000 | Integer.parseInt(value.replace("#", ""), 16);
                preview = ChatTheme.palette("custom", colors);
            }
        });
        addRenderableWidget(hex);
        syncHex();
    }

    private static boolean valid(String text) {
        return text.matches("#?[0-9a-fA-F]{6}");
    }

    private void syncHex() {
        preview = ChatTheme.palette("custom", colors);
        hex.setValue(String.format(Locale.ROOT, "#%06X", colors[selected] & 0xFFFFFF));
    }

    private void slide(double x) {
        int value = (int)Math.round(255 * Math.max(0, Math.min(1, (x - track) / length)));
        int shift = SHIFTS[drag];
        colors[selected] = (colors[selected] & ~(255 << shift)) | value << shift;
        syncHex();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void save() {
        if (!valid(hex.getValue())) return;
        ChatTheme.saveCustom(colors);
        onClose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            save();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return false;
        int dy = (int)y - top;
        if (dy >= 19 && dy < 147 && x >= left && x < left + 90) {
            selected = (dy - 19) / 16;
            syncHex();
            return true;
        }
        if (dy >= 100 && dy < 145 && x >= track - 3 && x <= track + length + 3) {
            drag = (dy - 100) / 15;
            slide(x);
            return true;
        }
        if (dy >= 152 && dy < 171) {
            if (x >= right - 86 && x < right) save();
            else if (x >= right - 143 && x < right - 90) onClose();
            else if (x >= left && x < left + 89) {
                colors = source.colors();
                syncHex();
            }
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (drag < 0) return super.mouseDragged(x, y, button, dx, dy);
        slide(x);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        drag = -1;
        return super.mouseReleased(x, y, button);
    }

    private void label(GuiGraphics g, String text, int x, int y, int color) {
        g.drawString(font, text, x, top + y, color, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float tick) {
        ChatTheme ui = ChatTheme.current();
        g.fill(0, 0, width, height, ui.ground);
        Ui.center(g, font, Component.literal("Theme editor").withStyle(UiFont.bold()), width / 2, top + 4, ui.strong);
        for (int i = 0; i < LABELS.length; i++) {
            int y = 19 + i * 16;
            boolean over = mx >= left && mx < left + 90 && my >= top + y && my < top + y + 16;
            Ui.pill(g, left, top + y, 89, 15, i == selected ? ui.selected : over ? ui.hover : ui.rail);
            Ui.framed(g, left + 4, top + y + 2, 11, 11, colors[i], ui.outline);
            label(g, LABELS[i], left + 19, y + 4, i == selected ? ui.accent : ui.text);
        }
        int x = left + 97;
        Ui.surface(g, x, top + 19, right - x, 56, preview.ground, preview.outline);
        g.fill(x + 1, top + 20, x + 56, top + 74, preview.rail);
        Ui.pill(g, x + 3, top + 24, 50, 14, preview.selected);
        label(g, "# Global", x + 6, 27, preview.accent);
        label(g, "# Team", x + 6, 44, preview.muted);
        label(g, "Alex", x + 62, 25, preview.secondary);
        label(g, Ui.fit(font, "See you at spawn!", Math.max(1, right - x - 68)), x + 62, 38, preview.text);
        Ui.surface(g, x + 60, top + 54, right - x - 65, 16, preview.field, preview.accent);
        label(g, "Message", x + 64, 58, preview.muted);
        boolean valid = valid(hex.getValue());
        label(g, valid ? LABELS[selected] : "Use 6 hex digits", x, 84, valid ? ui.strong : ui.danger);
        hex.render(g, mx, my, tick);
        for (int i = 0; i < 3; i++) {
            int shift = SHIFTS[i];
            int base = colors[selected] & ~(255 << shift);
            int value = (colors[selected] >>> shift) & 255;
            int y = 103 + i * 15;
            label(g, "RGB".substring(i, i + 1), x, y, ui.text);
            for (int p = 0; p < length; p++) {
                g.fill(track + p, top + y, track + p + 1, top + y + 8, base | (p * 255 / (length - 1)) << shift);
            }
            int knob = track + value * length / 255;
            Ui.framed(g, knob - 2, top + y - 2, 5, 12, 0xFFFFFFFF, 0xFF101722);
            label(g, Integer.toString(value), right - 22, y, ui.text);
        }
        Ui.pill(g, left, top + 152, 89, 18, ui.selected);
        label(g, "Reset edits", left + 10, 157, ui.text);
        Ui.pill(g, right - 143, top + 152, 53, 18, ui.selected);
        label(g, "Cancel", right - 135, 157, ui.text);
        Ui.pill(g, right - 86, top + 152, 86, 18, valid ? ui.accent : ui.outline);
        label(g, "Save custom", right - 76, 157, ui.onAccent);
    }
}
