package com.infinitegamingservers.prism;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

enum PrismPermission {
    LOOKUP("infiniteprism.lookup", 3),
    CLAIMS("infiniteprism.claims", 3),
    ROLLBACK("infiniteprism.rollback", 4),
    ROLLBACK_CLAIMED("infiniteprism.rollback.claimed", 4),
    RESTORE("infiniteprism.restore", 4),
    RESTORE_CLAIMED("infiniteprism.restore.claimed", 4),
    CLEARLAG("infiniteprism.clearlag", 4);

    private final String node;
    private final int operatorLevel;

    PrismPermission(String node, int operatorLevel) {
        this.node = node;
        this.operatorLevel = operatorLevel;
    }

    boolean allows(CommandSourceStack source) {
        Prism prism = Prism.get(source.getServer());
        if (prism != null && prism.luckPermsLoaded && source.getEntity() instanceof ServerPlayer player) {
            Boolean result = LuckPermsAccess.check(player, node);
            if (result != null) return result;
        }
        return source.hasPermission(operatorLevel);
    }

    private static final class LuckPermsAccess {
        static Boolean check(ServerPlayer player, String node) {
            LuckPerms api;
            try {
                api = LuckPermsProvider.get();
            } catch (IllegalStateException | LinkageError unavailable) {
                return null;
            }
            var user = api.getUserManager().getUser(player.getUUID());
            if (user == null) return null;
            var contexts = api.getContextManager();
            var options = contexts.getQueryOptions(user).orElseGet(contexts::getStaticQueryOptions);
            return switch (user.getCachedData().getPermissionData(options).checkPermission(node)) {
                case TRUE -> true;
                case FALSE -> false;
                case UNDEFINED -> null;
            };
        }
    }
}
