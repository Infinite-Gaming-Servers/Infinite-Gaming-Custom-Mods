package com.infinitecommunications.chat.tabs;

import java.util.List;

import net.minecraft.client.GuiMessage;

/** Acces au contenu affiche par le chat de Minecraft (implemente par ChatComponentMixin). */
public interface ChatView {
    String infinite_communications_chat$headFor(net.minecraft.util.FormattedCharSequence text);

    /** Remplace les messages affiches (du plus recent au plus ancien). */
    void infinite_communications_chat$show(List<GuiMessage> newestFirst);

    /** Messages actuellement affiches, du plus recent au plus ancien. */
    List<GuiMessage> infinite_communications_chat$shown();

    /** Message affiche sous la souris (chat ouvert), ou null. */
    GuiMessage infinite_communications_chat$messageAt(double mouseX, double mouseY);

    /** Le joueur a remonte le chat (il ne voit plus les derniers messages). */
    boolean infinite_communications_chat$scrolledUp();

    /** Messages arrives depuis que le joueur a remonte le chat. */
    int infinite_communications_chat$unseen();
}
