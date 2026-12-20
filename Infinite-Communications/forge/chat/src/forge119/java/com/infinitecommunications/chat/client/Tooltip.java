package com.infinitecommunications.chat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

record Tooltip(Component message) {
    static Tooltip create(Component text) { return new Tooltip(text); }

    void render(PoseStack pose, int x, int y) {
        var game = Minecraft.getInstance();
        if (game.screen != null) {
            game.screen.renderTooltip(pose, game.font.split(message, Math.min(240, game.screen.width - 24)), x, y);
        }
    }
}
