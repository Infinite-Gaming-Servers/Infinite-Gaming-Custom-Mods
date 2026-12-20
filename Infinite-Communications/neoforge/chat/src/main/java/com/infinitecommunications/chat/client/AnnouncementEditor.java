package com.infinitecommunications.chat.client;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

final class AnnouncementEditor extends ThemedScreen {
    private static final int PREVIEW_LINE_HEIGHT = 15;
    private final Consumer<String> apply;
    private String draft;
    private List<FormattedCharSequence> preview = List.of();
    private int left, span, top, rows, offset;

    AnnouncementEditor(Screen parent, String draft, Consumer<String> apply) {
        super(Component.literal("Announcement editor"), parent);
        this.draft = draft;
        this.apply = apply;
    }

    @Override
    protected void init() {
        font = UiFont.get();
        span = Math.min(500, width - 32);
        left = (width - span) / 2;
        top = Math.min(154, height / 2);
        rows = Math.max(1, (height - top - 68) / PREVIEW_LINE_HEIGHT);
        MultiLineEditBox box = new MultiLineEditBox(font, left, 34, span, top - 40,
                Component.literal("Write a message or paste MiniMessage markup"), title);
        box.setCharacterLimit(4096);
        box.setValueListener(this::update);
        box.setValue(draft);
        update(draft);
        addRenderableWidget(box);
        setInitialFocus(box);
        addRenderableWidget(FlatButton.of(Component.literal("Cancel"), b -> onClose())
                .bounds(width / 2 - 98, height - 28, 94, 20).build());
        addRenderableWidget(FlatButton.of(Component.literal("Use draft"), b -> {
            apply.accept(draft);
            onClose();
        }).bounds(width / 2 + 4, height - 28, 94, 20).primary().build());
        addRenderableWidget(FlatButton.of(Component.literal("<"), b -> offset = Math.max(0, offset - rows))
                .bounds(left + span - 46, top + 9, 20, 16).build());
        addRenderableWidget(FlatButton.of(Component.literal(">"), b -> offset = Math.min(Math.max(0, preview.size() - rows), offset + rows))
                .bounds(left + span - 22, top + 9, 20, 16).build());
    }

    private void update(String text) {
        draft = text;
        preview = font.split(AnnouncementPreview.parse(text), span - 18);
        offset = Math.max(0, preview.size() - rows);
    }

    @Override
    protected void drawContent(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, "Live preview", left, top + 12, theme.accent, false);
        int visible = Math.min(rows, preview.size() - offset);
        Ui.pill(graphics, left, top + 28, span, Math.max(1, visible) * PREVIEW_LINE_HEIGHT + 8, theme.ground);
        if (draft.isBlank()) {
            graphics.drawString(font, "Enter a message to preview it.", left + 9, top + 33, theme.muted, false);
            return;
        }
        for (int i = 0; i < visible; i++) {
            graphics.drawString(font, theme.adaptChat(preview.get(offset + i)), left + 9, top + 33 + PREVIEW_LINE_HEIGHT * i, theme.text, false);
        }
    }
}
