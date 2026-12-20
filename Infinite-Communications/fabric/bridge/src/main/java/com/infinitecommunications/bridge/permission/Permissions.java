package com.infinitecommunications.bridge.permission;

import com.infinitecommunications.bridge.InfiniteCommunicationsBridge;
import com.infinitecommunications.bridge.platform.Platform;
import net.luckperms.api.LuckPermsProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

public final class Permissions {
    public static final Node BAN = staff("command.ban");
    public static final Node MUTE = staff("command.mute");
    public static final Node WARN = staff("command.warn");
    public static final Node HISTORY = staff("command.history");
    public static final Node UNLINK = staff("command.unlink");
    public static final Node ADMIN = new Node("command.admin", 3);
    public static final Node STAFF_CHAT = staff("chat.staff");
    public static final Node CHANNELS_MANAGE = staff("chat.channels.manage");
    public static final Node POLLS = staff("chat.polls");
    public static final Node CHAT_MODERATE = staff("chat.moderate");
    public static final Node ANNOUNCEMENTS = staff("chat.announcements");
    public static final Node CHAT_FILTER = staff("chat.filter");
    public static final Node REPORTS = staff("chat.reports");
    public static final Node MENTION_EVERYONE = staff("chat.mention.everyone");
    public static final Node VERIFICATION_BYPASS = new Node("verification.bypass", -1);

    private Permissions() {}

    public record Node(String name, int fallbackLevel) {
        public String getNodeName() {
            return InfiniteCommunicationsBridge.MOD_ID + "." + name;
        }
    }

    private static Node staff(String name) {
        return new Node(name, 2);
    }

    public static boolean has(ServerPlayer player, Node node) {
        if (Platform.isModLoaded("luckperms")) {
            try {
                var result = LuckPermsPermissions.check(player, node);
                if (result != null) {
                    return result;
                }
            } catch (RuntimeException ignored) {
                // Login may evaluate permissions before the LuckPerms user is loaded.
            }
        }
        return node.fallbackLevel() >= 0 && player.hasPermissions(node.fallbackLevel());
    }

    public static boolean has(CommandSourceStack source, Node node) {
        ServerPlayer player = source.getPlayer();
        return player == null ? node != VERIFICATION_BYPASS && source.hasPermission(node == ADMIN ? 3 : 2) : has(player, node);
    }

    private static final class LuckPermsPermissions {
        static Boolean check(ServerPlayer player, Node node) {
            var api = LuckPermsProvider.get();
            var user = api.getUserManager().getUser(player.getUUID());
            if (user == null) {
                return null;
            }
            var query = api.getContextManager().getQueryOptions(user)
                    .orElseGet(api.getContextManager()::getStaticQueryOptions);
            var result = user.getCachedData().getPermissionData(query).checkPermission(node.getNodeName());
            return result == net.luckperms.api.util.Tristate.UNDEFINED ? null : result.asBoolean();
        }
    }
}
