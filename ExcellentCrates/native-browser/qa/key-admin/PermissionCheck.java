package dev.igs.crates.preview;

import java.lang.reflect.Proxy;
import java.util.*;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.util.Tristate;

public class PermissionCheck {
    static final Map<String,Tristate> nodes = new HashMap<>();
    static final UUID player = UUID.randomUUID();

    static Object fixture(Class<?> type) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "getUser" -> player.equals(args[0]) ? fixture(method.getReturnType()) : null;
                case "getQueryOptions" -> Optional.of(fixture(net.luckperms.api.query.QueryOptions.class));
                case "checkPermission" -> nodes.getOrDefault(args[0], Tristate.UNDEFINED);
                case "getUserManager","getCachedData","getPermissionData","getContextManager" -> fixture(method.getReturnType());
                default -> throw new AssertionError(method);
            };
        });
    }

    public static void main(String[] args) throws Exception {
        var status = CratePermission.STATUS;
        assert status.allows(player,true,false);
        assert !status.allows(player,false,false);
        assert !status.allows(player,true,true);
        var register = LuckPermsProvider.class.getDeclaredMethod("register",LuckPerms.class);
        register.setAccessible(true);
        register.invoke(null,fixture(LuckPerms.class));
        assert !status.allows(UUID.randomUUID(),true,true);
        assert status.allows(player,true,true);
        assert !status.allows(player,false,true);
        nodes.put("igs.crates.admin",Tristate.TRUE);
        assert status.allows(player,false,true);
        assert CratePermission.VALIDATE.allows(player,false,true);
        nodes.put("igs.crates.admin.status",Tristate.FALSE);
        assert !status.allows(player,true,true);
        nodes.put("igs.crates.admin",Tristate.FALSE);
        assert !CratePermission.VALIDATE.allows(player,true,true);
        nodes.put("igs.crates.admin.status",Tristate.TRUE);
        assert status.allows(player,false,true);
        assert !CratePermission.RELOAD.allows(player,true,true);
        nodes.put("igs.crates.admin.reload",Tristate.TRUE);
        assert CratePermission.RELOAD.allows(player,false,true);
        assert !CratePermission.VALIDATE.allows(player,false,true);
        nodes.put("igs.crates.admin.keys",Tristate.TRUE);
        assert CratePermission.KEY_GIVE.allows(player,false,true);
        assert CratePermission.KEY_TAKE.allows(player,false,true);
        nodes.put("igs.crates.admin.keys.give",Tristate.FALSE);
        assert !CratePermission.KEY_GIVE.allows(player,true,true);
        nodes.put("igs.crates.admin.keys",Tristate.FALSE);
        nodes.put("igs.crates.admin.keys.balance",Tristate.TRUE);
        assert CratePermission.KEY_BALANCE.allows(player,false,true);
        assert !CratePermission.KEY_TAKE.allows(player,true,true);
        nodes.put("igs.crates.admin",Tristate.TRUE);
        assert !CratePermission.PLAY.allows(player,false,true);
        nodes.put("igs.crates.play",Tristate.TRUE);
        assert CratePermission.PLAY.allows(player,false,true);
        nodes.put("igs.crates.play",Tristate.FALSE);
        assert !CratePermission.PLAY.allows(player,true,true);
        System.out.println("PASS");
    }
}
