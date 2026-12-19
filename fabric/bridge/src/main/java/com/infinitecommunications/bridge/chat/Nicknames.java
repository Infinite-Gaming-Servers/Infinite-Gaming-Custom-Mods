package com.infinitecommunications.bridge.chat;

import com.infinitecommunications.bridge.Bridge;
import com.infinitecommunications.bridge.util.Text;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Display labels are independent of the account names used by commands and stored messages. */
public final class Nicknames {
    private static final boolean FTB_NICKNAME = hasFtbNickname();
    private static final Map<ServerPlayer, String> NAMES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Boolean> SAVING = new WeakHashMap<>();

    private Nicknames() {}

    public static String display(ServerPlayer player) {
        String accountName = player.getGameProfile().getName();
        String providerLabel = Text.stripFormatting(player.getDisplayName().getString()).strip();
        return chooseDisplayName(accountName, providerLabel, NAMES.get(player), FTB_NICKNAME);
    }

    static String chooseDisplayName(String accountName, String providerLabel, String bridgeNickname,
                                    boolean ftbManagesNicknames) {
        String displayName = providerLabel.isEmpty() || providerLabel.length() > 64 ? accountName : providerLabel;
        if (ftbManagesNicknames) return displayName;
        return bridgeNickname == null || bridgeNickname.isEmpty() ? displayName : bridgeNickname;
    }

    public static void load(Bridge bridge, ServerPlayer player) {
        if (bridge.repository() == null) return;
        bridge.repository().nickname(player.getUUID()).thenAccept(name ->
                bridge.runOnMain(() -> NAMES.putIfAbsent(player, name)));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        if (dispatcher.getRoot().getChild("nickname") != null || FTB_NICKNAME) return;
        dispatcher.register(Commands.literal("nickname").requires(source -> source.getEntity() instanceof ServerPlayer)
                .executes(context -> save(context.getSource().getPlayerOrException(), ""))
                .then(Commands.argument("nickname", StringArgumentType.greedyString())
                        .executes(context -> save(context.getSource().getPlayerOrException(),
                                StringArgumentType.getString(context, "nickname").strip()))));
    }

    private static boolean hasFtbNickname() {
        try {
            Class.forName("dev.ftb.mods.ftbessentials.commands.impl.chat.NicknameCommand", false,
                    Nicknames.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError absent) {
            return false;
        }
    }

    private static int save(ServerPlayer player, String name) {
        if (!name.isEmpty() && !name.matches("[\\p{L}\\p{N}_ -]{1,24}")) {
            player.sendSystemMessage(Component.literal("Use up to 24 letters, numbers, spaces, underscores or hyphens."));
            return 0;
        }
        Bridge bridge = Bridge.get();
        if (bridge == null || bridge.repository() == null) {
            player.sendSystemMessage(Component.literal("Nickname storage is temporarily unavailable."));
            return 0;
        }
        if (SAVING.putIfAbsent(player, true) != null) {
            player.sendSystemMessage(Component.literal("A nickname change is already being saved."));
            return 0;
        }
        bridge.repository().saveNickname(player.getUUID(), player.getGameProfile().getName(), Bridge.serverId(), name)
                .whenComplete((ignored, error) -> bridge.runOnMain(() -> {
                    SAVING.remove(player);
                    if (error != null) {
                        player.sendSystemMessage(Component.literal("Could not save your nickname. Please try again."));
                        return;
                    }
                    NAMES.put(player, name);
                    player.sendSystemMessage(Component.literal(name.isEmpty() ? "Nickname cleared." : "Nickname changed to " + name + "."));
                }));
        return 1;
    }
}
