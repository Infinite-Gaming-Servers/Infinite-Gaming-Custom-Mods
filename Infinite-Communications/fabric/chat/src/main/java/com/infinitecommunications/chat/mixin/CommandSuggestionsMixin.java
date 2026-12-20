package com.infinitecommunications.chat.mixin;

import java.util.concurrent.CompletableFuture;

import com.mojang.brigadier.suggestion.Suggestions;
import com.infinitecommunications.chat.client.TabBar;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mentions et emojis : des qu'on tape "@" ou ":" suivi d'une lettre dans le chat, les pseudos, les mentions de groupe
 * ou les emojis sont proposes, sans attendre la touche Tab.
 */
@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {

    @Shadow @Final private Screen screen;

    @ModifyConstant(method = "showSuggestions", constant = @Constant(intValue = 12))
    private int infinite_communications_chat$suggestionBottom(int bottom) {
        return screen instanceof ChatScreen ? bottom + TabBar.suggestionOffset() : bottom;
    }

    @ModifyConstant(method = "renderUsage", constant = @Constant(intValue = 14))
    private int infinite_communications_chat$usageBottom(int bottom) {
        return screen instanceof ChatScreen ? bottom + TabBar.suggestionOffset() : bottom;
    }

    @Shadow
    @Final
    EditBox input;

    @Shadow
    private CompletableFuture<Suggestions> pendingSuggestions;

    @Shadow
    public abstract void showSuggestions(boolean narrateFirstSuggestion);

    @Inject(method = "updateCommandInfo", at = @At("RETURN"))
    private void infinite_communications_chat$showMentions(CallbackInfo ci) {
        String text = input.getValue();
        int cursor = input.getCursorPosition();
        if (text.startsWith("/") || cursor <= 0 || cursor > text.length()) {
            return;
        }
        String beforeCursor = text.substring(0, cursor);
        int start = beforeCursor.lastIndexOf(' ') + 1;
        String word = beforeCursor.substring(start);
        CompletableFuture<Suggestions> pending = pendingSuggestions;
        if (word.length() >= 2 && (word.startsWith("@") || word.startsWith(":")) && pending != null && pending.isDone()
                && !pending.join().isEmpty()) {
            showSuggestions(false);
        }
    }
}
