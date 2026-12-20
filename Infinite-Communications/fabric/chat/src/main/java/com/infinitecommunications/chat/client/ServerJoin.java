package com.infinitecommunications.chat.client;

import com.infinitecommunications.chat.net.TabsProtocol;
import com.infinitecommunications.chat.tabs.TabState;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.minecraft.network.chat.Component;

/**
 * "/infinite_communications_chat join <serveur>" (commande du client, declenchee en cliquant sur un message venu d'un autre
 * serveur) : propose de rejoindre ce serveur. Seuls les serveurs annonces par Infinite Communications Bridge sont accessibles.
 */
public final class ServerJoin {

    private ServerJoin() {
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommandManager.literal("infinite_communications_chat")
                .then(ClientCommandManager.literal("join")
                        .then(ClientCommandManager.argument("server", StringArgumentType.word())
                                .executes(ctx -> {
                                    Minecraft mc = Minecraft.getInstance();
                                    String id = StringArgumentType.getString(ctx, "server");
                                    // Apres la commande : le chat se ferme d'abord, puis on ouvre la confirmation.
                                    mc.tell(() -> confirm(id));
                                    return 1;
                                }))));
    }

    public static void confirm(String id) {
        Minecraft mc = Minecraft.getInstance();
        if (!TabState.isJoinable(id)) {
            return;
        }
        TabsProtocol.ServerInfo server = TabState.server(id);
        mc.setScreen(new ThemedConfirmScreen(accepted -> {
            if (accepted) {
                join(server);
            } else {
                mc.setScreen(null);
            }
        }, Component.translatable("infinite_communications_chat.join.title", server.name()),
                Component.translatable("infinite_communications_chat.join.text", server.name())));
    }

    private static void join(TabsProtocol.ServerInfo server) {
        Minecraft mc = Minecraft.getInstance();
        JoinMultiplayerScreen parent = new JoinMultiplayerScreen(new TitleScreen());
        if (mc.level != null) {
            mc.level.disconnect();
        }
        mc.disconnect(parent);
        ServerData data = new ServerData(server.name(), server.address(), ServerData.Type.OTHER);
        ConnectScreen.startConnecting(parent, mc, ServerAddress.parseString(server.address()), data, false, null);
    }
}
