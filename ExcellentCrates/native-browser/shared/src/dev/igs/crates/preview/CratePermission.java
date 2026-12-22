package dev.igs.crates.preview;

import java.util.UUID;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.util.Tristate;

/** Only query loaded online users. Never perform storage lookups on the server thread. */
enum CratePermission {
    RELOAD("igs.crates.admin.reload"),
    KEYS("igs.crates.admin.keys"),
    STATUS("igs.crates.admin.status"),
    VALIDATE("igs.crates.admin.validate");

    private static final String ADMIN = "igs.crates.admin";
    private final String node;

    CratePermission(String node) {
        this.node = node;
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
            if (decision == Tristate.UNDEFINED) decision = data.checkPermission(ADMIN);
            return decision == Tristate.UNDEFINED ? operator : decision == Tristate.TRUE;
        }
    }
}
