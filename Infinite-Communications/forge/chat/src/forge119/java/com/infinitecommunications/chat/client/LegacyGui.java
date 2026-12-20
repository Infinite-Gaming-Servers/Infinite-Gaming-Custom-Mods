package com.infinitecommunications.chat.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

final class LegacyGui extends GuiComponent {
    private LegacyGui() {}

    static int drawString(PoseStack pose, Font font, String text, int x, int y, int color, boolean shadow) {
        return shadow ? font.drawShadow(pose, text, x, y, color) : font.draw(pose, text, x, y, color);
    }

    static int drawString(PoseStack pose, Font font, Component text, int x, int y, int color, boolean shadow) {
        return shadow ? font.drawShadow(pose, text, x, y, color) : font.draw(pose, text, x, y, color);
    }

    static int drawString(PoseStack pose, Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        return shadow ? font.drawShadow(pose, text, x, y, color) : font.draw(pose, text, x, y, color);
    }

    static void blit(PoseStack pose, ResourceLocation image, int x, int y, int w, int h,
                     float u, float v, int sw, int sh, int width, int height) {
        RenderSystem.setShaderTexture(0, image);
        GuiComponent.blit(pose, x, y, w, h, u, v, sw, sh, width, height);
    }

    static void face(PoseStack pose, ResourceLocation skin, int x, int y, int size) {
        RenderSystem.setShaderTexture(0, skin);
        PlayerFaceRenderer.draw(pose, x, y, size);
    }

    static void enableScissor(PoseStack pose, int left, int top, int right, int bottom) {
        GuiComponent.enableScissor(left, top, right, bottom);
    }

    static void command(String command) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.commandSigned(command, null);
    }

    static void chat(String text) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.chatSigned(text, null);
    }
}
