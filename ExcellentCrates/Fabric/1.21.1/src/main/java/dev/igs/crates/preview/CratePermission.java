package dev.igs.crates.preview;

import java.util.UUID;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.util.Tristate;

/** Only query loaded online users. Never perform storage lookups on the server thread. */
enum CratePermission {
    PLAY("igs.crates.play"),
    RELOAD("igs.crates.admin.reload"),
    KEY_BALANCE("igs.crates.admin.keys.balance"),
    KEY_GIVE("igs.crates.admin.keys.give"),
    KEY_TAKE("igs.crates.admin.keys.take"),
    STATUS("igs.crates.admin.status"),
    VALIDATE("igs.crates.admin.validate");

    private static final String ADMIN = "igs.crates.admin";
    private final String node;

    CratePermission(String node) {
        this.node = node;
    }

    static CratePermission keyAction(int sign) {
        return sign == 0 ? KEY_BALANCE : sign > 0 ? KEY_GIVE : KEY_TAKE;
    }

    boolean allows(UUID player, boolean operator, boolean installed) {
        if (!installed) return operator;
        try {
            return Cached.check(player, node, operator);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    // Isolate the optional API so servers without LuckPerms can still load the commands.
    private static final class Cached {
        static boolean check(UUID player, String node, boolean operator) {
            var api = LuckPermsProvider.get();
            var user = api.getUserManager().getUser(player);
            if (user == null) return false;
            var options = api.getContextManager().getQueryOptions(user);
            if (options.isEmpty()) return false;
            var data = user.getCachedData().getPermissionData(options.get());
            var decision = data.checkPermission(node);
            if (decision == Tristate.UNDEFINED && node.startsWith("igs.crates.admin.keys."))
                decision = data.checkPermission("igs.crates.admin.keys");
            if (!node.equals(PLAY.node) && decision == Tristate.UNDEFINED) decision = data.checkPermission(ADMIN);
            return decision == Tristate.UNDEFINED ? operator : decision == Tristate.TRUE;
        }
    }
}
