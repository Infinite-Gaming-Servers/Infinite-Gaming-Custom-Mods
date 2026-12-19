package com.infinitecommunications.chat.mixin;

import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Position du texte affiche et de la selection, pour dessiner la zone de saisie de l'ecran des salons. */
@Mixin(EditBox.class)
public interface EditBoxAccessor {

    @Accessor("displayPos")
    int infinite_communications_chat$displayPos();

    @Accessor("displayPos")
    void infinite_communications_chat$setDisplayPos(int position);

    @Accessor("suggestion")
    String infinite_communications_chat$suggestion();

    @Accessor("highlightPos")
    int infinite_communications_chat$highlightPos();
}
