package com.infinitecommunications.chat.mixin;

import java.util.List;
import java.util.Map;

import com.infinitecommunications.chat.ChatConfig;
import com.infinitecommunications.chat.client.TabBar;
import com.infinitecommunications.chat.client.ChatHeads;
import com.infinitecommunications.chat.client.MessageMenu;
import com.infinitecommunications.chat.tabs.ChatView;
import com.google.common.collect.MapMaker;
import com.infinitecommunications.chat.tabs.TabState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Le chat de Minecraft n'affiche que l'onglet actif.
 *
 * <p>Chaque message suit le chemin normal de Minecraft jusqu'au bout de sa creation : les autres mods de chat
 * (tetes des joueurs, dechiffrement de No Chat Reports...) le decorent comme d'habitude. On intervient
 * seulement au moment de l'afficher et de le ranger : il est garde dans l'historique d'InfiniteCommunicationsChat, tel
 * quel, et n'entre dans l'affichage que si l'onglet actif l'accepte. En changeant d'onglet, on reaffiche ces
 * memes messages, avec leurs decorations.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin implements ChatView {

    private static final String ADD_MESSAGE =
            "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V";
    private static final String STORE_MESSAGE =
            "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V";

    @Shadow
    @Final
    private List<GuiMessage> allMessages;

    @Shadow
    @Final
    private List<GuiMessage.Line> trimmedMessages;

    /** Pour chaque ligne affichee, le message dont elle fait partie (un long message tient sur plusieurs lignes). */
    @Unique
    private Map<GuiMessage.Line, GuiMessage> infinite_communications_chat$lineOwners;
    @Unique
    private GuiMessage infinite_communications_chat$displaying;
    /**
     * Lignes des messages avec une tete : l'auteur pour la premiere ligne, "" pour les suivantes (decalees
     * d'autant). Les lignes sans tete n'y sont pas.
     */
    @Unique
    private Map<FormattedCharSequence, String> infinite_communications_chat$heads;
    @Unique
    private String infinite_communications_chat$headSender;
    /** Regroupement des messages repetes : le dernier message recu, son texte, son onglet et son compte. */
    @Unique
    private GuiMessage infinite_communications_chat$lastMessage;
    @Unique
    private String infinite_communications_chat$lastPlain;
    @Unique
    private String infinite_communications_chat$lastKind;
    @Unique
    private int infinite_communications_chat$repeat;
    @Unique
    private String infinite_communications_chat$pendingPlain;
    @Unique
    private String infinite_communications_chat$pendingKind;
    @Unique
    private int infinite_communications_chat$pendingRepeat;
    @Unique
    private boolean infinite_communications_chat$firstLine;

    /** Message en cours d'ajout ; null en dehors d'un ajout (reaffichage, redimensionnement...). */
    @Unique
    private TabState.Incoming infinite_communications_chat$adding;
    @Shadow
    private void refreshTrimmedMessage() {
        throw new AssertionError("mixin");
    }

    @Shadow
    public abstract void resetChatScroll();

    @Shadow
    private int chatScrollbarPos;

    /** Messages arrives pendant que le chat est remonte (bouton "nouveaux messages"). */
    @Unique
    private int infinite_communications_chat$unseenCount;

    @Shadow
    private int getMessageIndexAt(double mouseY) {
        throw new AssertionError("mixin");
    }

    @Shadow
    private double screenToChatX(double x) {
        throw new AssertionError("mixin");
    }

    @Shadow
    private double screenToChatY(double y) {
        throw new AssertionError("mixin");
    }

    /**
     * Tables creees au premier usage : un message peut arriver avant que les initialisations ajoutees au
     * constructeur n'aient ete appliquees (le chat est parfois recree par d'autres mods).
     */
    @Unique
    private Map<GuiMessage.Line, GuiMessage> infinite_communications_chat$owners() {
        if (infinite_communications_chat$lineOwners == null) {
            infinite_communications_chat$lineOwners = new MapMaker().weakKeys().makeMap();
        }
        return infinite_communications_chat$lineOwners;
    }

    @Unique
    private Map<FormattedCharSequence, String> infinite_communications_chat$headLines() {
        if (infinite_communications_chat$heads == null) {
            infinite_communications_chat$heads = new MapMaker().weakKeys().makeMap();
        }
        return infinite_communications_chat$heads;
    }

    @Inject(method = "refreshTrimmedMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent;" + STORE_MESSAGE))
    private void infinite_communications_chat$reuseMessage(CallbackInfo ci, @Local GuiMessage message) {
        infinite_communications_chat$displaying = message;
    }

    @Inject(method = STORE_MESSAGE, at = @At("HEAD"), cancellable = true)
    private void infinite_communications_chat$beginLines(Component content, MessageSignature signature, int addedTime,
                                                        GuiMessageTag tag, boolean refreshing, CallbackInfo ci) {
        GuiMessage message = infinite_communications_chat$displaying;
        if (!refreshing) {
            message = new GuiMessage(addedTime, content, signature, tag);
            infinite_communications_chat$record(message);
            if (infinite_communications_chat$adding != null
                    && !TabState.displays(infinite_communications_chat$adding, message.content())) {
                ci.cancel();
                return;
            }
            infinite_communications_chat$displaying = message;
        }
        String sender = infinite_communications_chat$adding != null ? infinite_communications_chat$adding.sender() : null;
        if (sender == null || sender.isEmpty()) {
            TabState.Meta meta = TabState.metaOf(message);
            sender = meta != null && !meta.sender().isEmpty() ? meta.sender() : ChatHeads.senderIn(content);
        }
        infinite_communications_chat$headSender = !net.minecraftforge.fml.ModList.get().isLoaded("showcaseitem") && ChatHeads.hasHead(sender) ? sender : null;
        infinite_communications_chat$firstLine = true;
    }

    @Inject(method = STORE_MESSAGE, at = @At("RETURN"))
    private void infinite_communications_chat$endLines(CallbackInfo ci) {
        infinite_communications_chat$displaying = null;
        infinite_communications_chat$headSender = null;
    }

    @ModifyArg(method = STORE_MESSAGE, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"), index = 1)
    private int infinite_communications_chat$narrow(int width) {
        return infinite_communications_chat$headSender != null ? Math.max(1, width - ChatHeads.SPACE) : width;
    }

    /** Historique plus long que les 100 messages de Minecraft. */
    @ModifyConstant(method = STORE_MESSAGE, constant = @Constant(intValue = 100, ordinal = 1))
    private int infinite_communications_chat$maxMessages(int vanilla) {
        return Math.max(vanilla, ChatConfig.HISTORY.get());
    }

    /** Lignes que l'on peut faire defiler (un message peut en prendre plusieurs). */
    @ModifyConstant(method = STORE_MESSAGE, constant = @Constant(intValue = 100, ordinal = 0))
    private int infinite_communications_chat$maxLines(int vanilla) {
        return Math.max(vanilla, ChatConfig.HISTORY.get() * 3);
    }

    /** Tete devant la premiere ligne d'un message, et texte decale sur toutes ses lignes. */
    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent;fill(Lcom/mojang/blaze3d/vertex/PoseStack;IIIII)V", ordinal = 0), index = 5)
    private int infinite_communications_chat$historyColor(int original) {
        return com.infinitecommunications.chat.client.ChatTheme.current().historyBackground(original);
    }

    // Keep the rendered history, hover targets and delayed-message click area together.
    @ModifyConstant(method = "render", constant = @Constant(doubleValue = 8.0))
    private double infinite_communications_chat$historyTranslation(double y) {
        return y - TabBar.lift();
    }

    @ModifyConstant(method = {"screenToChatY", "handleChatQueueClicked"}, constant = @Constant(doubleValue = 40.0))
    private double infinite_communications_chat$hitTestBottom(double bottom) {
        return bottom + TabBar.lift();
    }

    @Inject(method = "getHeight()I", at = @At("RETURN"), cancellable = true)
    private void infinite_communications_chat$fitHistory(CallbackInfoReturnable<Integer> cir) {
        int lift = TabBar.lift();
        if (lift == 0) return;
        int available = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight() - 40 - lift - 4;
        double scale = ((ChatComponent) (Object) this).getScale();
        int limit = Math.max(18, (int) (available / scale));
        if (cir.getReturnValueI() > limit) cir.setReturnValue(limit);
    }

    @Override
    public String infinite_communications_chat$headFor(FormattedCharSequence text) {
        return infinite_communications_chat$headLines().get(text);
    }

    /** Survol et clic : le texte commence apres la tete. */
    @Redirect(method = "getClickedComponentStyleAt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/StringSplitter;componentStyleAtWidth(Lnet/minecraft/util/FormattedCharSequence;I)Lnet/minecraft/network/chat/Style;"))
    private Style infinite_communications_chat$styleAfterHead(StringSplitter splitter, FormattedCharSequence text, int x) {
        return splitter.componentStyleAtWidth(text, infinite_communications_chat$headLines().containsKey(text) ? x - ChatHeads.SPACE : x);
    }

    /** Menu du clic droit ouvert : pas de survol des messages, son infobulle passerait par-dessus le menu. */
    @Inject(method = {"getClickedComponentStyleAt", "getMessageTagAt"}, at = @At("HEAD"), cancellable = true)
    private void infinite_communications_chat$noHoverUnderMenu(double mouseX, double mouseY, CallbackInfoReturnable<Object> cir) {
        if (MessageMenu.isOpen()) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "getTagIconLeft", at = @At("RETURN"), cancellable = true)
    private void infinite_communications_chat$tagAfterHead(GuiMessage.Line line, CallbackInfoReturnable<Integer> cir) {
        if (infinite_communications_chat$headLines().containsKey(line.content())) {
            cir.setReturnValue(cir.getReturnValue() + ChatHeads.SPACE);
        }
    }

    @ModifyArg(method = STORE_MESSAGE,
            at = @At(value = "INVOKE", target = "Ljava/util/List;add(ILjava/lang/Object;)V", ordinal = 0), index = 1)
    private Object infinite_communications_chat$ownLine(Object line) {
        if (infinite_communications_chat$displaying != null && line instanceof GuiMessage.Line l) {
            infinite_communications_chat$owners().put(l, infinite_communications_chat$displaying);
            if (infinite_communications_chat$headSender != null) {
                infinite_communications_chat$headLines().put(l.content(), infinite_communications_chat$firstLine ? infinite_communications_chat$headSender : "");
                infinite_communications_chat$firstLine = false;
            }
        }
        return line;
    }

    @ModifyArg(method = STORE_MESSAGE,
            at = @At(value = "INVOKE", target = "Ljava/util/List;add(ILjava/lang/Object;)V", ordinal = 1), index = 1)
    private Object infinite_communications_chat$storeMessage(Object vanilla) {
        return infinite_communications_chat$displaying == null ? vanilla : infinite_communications_chat$displaying;
    }

    /**
     * Heure du message (en tete de ligne ou au survol), et regroupement : un message identique au precedent (meme
     * texte, meme onglet) remplace celui-ci, avec le nombre de repetitions ("(x3)").
     */
    @ModifyVariable(method = ADD_MESSAGE, at = @At("HEAD"), argsOnly = true)
    private Component infinite_communications_chat$decorate(Component content) {
        int repeat = infinite_communications_chat$groupRepeat(content);
        Component decorated = TabState.decorate(content);
        if (repeat <= 1) {
            return decorated;
        }
        return decorated.copy().append(Component.literal(" (x" + repeat + ")").withStyle(ChatFormatting.GRAY));
    }

    /** @return le nombre de repetitions du message (1 : nouveau message) ; le precedent identique est retire. */
    @Unique
    private int infinite_communications_chat$groupRepeat(Component content) {
        String plain = content.getString();
        TabState.Incoming in = TabState.currentMessage(content);
        String kind = in.category() + "|" + in.key();
        GuiMessage previous = infinite_communications_chat$lastMessage;
        boolean same = ChatConfig.GROUP_REPEATS.get() && previous != null && !plain.isBlank()
                && plain.equals(infinite_communications_chat$lastPlain) && kind.equals(infinite_communications_chat$lastKind);
        infinite_communications_chat$pendingPlain = plain;
        infinite_communications_chat$pendingKind = kind;
        infinite_communications_chat$pendingRepeat = same ? infinite_communications_chat$repeat + 1 : 1;
        if (same) {
            allMessages.remove(previous);
            trimmedMessages.removeIf(line -> infinite_communications_chat$owners().get(line) == previous);
            TabState.forget(previous);
        }
        return infinite_communications_chat$pendingRepeat;
    }

    /** Barre orange pour les messages qui mentionnent le joueur. */
    @ModifyVariable(method = ADD_MESSAGE, at = @At("HEAD"), argsOnly = true)
    private GuiMessageTag infinite_communications_chat$mention(GuiMessageTag tag, Component content, MessageSignature signature,
                                              GuiMessageTag original) {
        return TabState.mentionTag(content, tag);
    }

    @Inject(method = ADD_MESSAGE, at = @At("HEAD"))
    private void infinite_communications_chat$beginAdd(Component content, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
        infinite_communications_chat$adding = TabState.currentMessage(content);
    }

    @Inject(method = ADD_MESSAGE, at = @At("RETURN"))
    private void infinite_communications_chat$endAdd(Component content, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
        infinite_communications_chat$adding = null;
        TabState.endMessage();
    }

    @Unique
    private void infinite_communications_chat$record(GuiMessage message) {
        if (infinite_communications_chat$adding != null) {
            // Dernier message recu, pour regrouper le suivant s'il est identique.
            infinite_communications_chat$lastMessage = message;
            infinite_communications_chat$lastPlain = infinite_communications_chat$pendingPlain;
            infinite_communications_chat$lastKind = infinite_communications_chat$pendingKind;
            infinite_communications_chat$repeat = infinite_communications_chat$pendingRepeat;
            TabState.record(message, infinite_communications_chat$adding);
            if (chatScrollbarPos > 0 && TabState.displays(infinite_communications_chat$adding, message.content())) {
                infinite_communications_chat$unseenCount++;
            }
        }
    }

    @Inject(method = "resetChatScroll", at = @At("HEAD"))
    private void infinite_communications_chat$seenAll(CallbackInfo ci) {
        infinite_communications_chat$unseenCount = 0;
    }

    @Inject(method = "scrollChat", at = @At("RETURN"))
    private void infinite_communications_chat$scrolled(int amount, CallbackInfo ci) {
        if (chatScrollbarPos == 0) {
            infinite_communications_chat$unseenCount = 0;
        }
    }

    @Override
    public boolean infinite_communications_chat$scrolledUp() {
        return chatScrollbarPos > 0;
    }

    @Override
    public int infinite_communications_chat$unseen() {
        return infinite_communications_chat$unseenCount;
    }

    @Inject(method = "clearMessages", at = @At("HEAD"))
    private void infinite_communications_chat$clear(boolean clearSentMsgHistory, CallbackInfo ci) {
        infinite_communications_chat$lastMessage = null;
        TabState.clearHistory();
    }

    @Override
    public void infinite_communications_chat$show(List<GuiMessage> newestFirst) {
        allMessages.clear();
        allMessages.addAll(newestFirst);
        resetChatScroll();
        refreshTrimmedMessage();
    }

    @Override
    public List<GuiMessage> infinite_communications_chat$shown() {
        return allMessages;
    }

    @Override
    public GuiMessage infinite_communications_chat$messageAt(double mouseX, double mouseY) {
        // Meme conversion que Minecraft : la recherche de ligne attend des coordonnees dans le repere du chat.
        double x = screenToChatX(mouseX);
        ChatComponent chat = (ChatComponent) (Object) this;
        if (x < -4 || x > chat.getWidth() / chat.getScale()) return null;
        int index = getMessageIndexAt(screenToChatY(mouseY));
        if (index < 0 || index >= trimmedMessages.size()) {
            return null;
        }
        return infinite_communications_chat$owners().get(trimmedMessages.get(index));
    }
}
