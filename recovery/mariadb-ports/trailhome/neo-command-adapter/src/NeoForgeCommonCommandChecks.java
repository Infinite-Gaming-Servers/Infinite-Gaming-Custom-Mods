package net.william278.huskhomes.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.kyori.adventure.audience.Audience;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.william278.huskhomes.HuskHomes;
import net.william278.huskhomes.user.CommandUser;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

public final class NeoForgeCommonCommandChecks {
    private static int tests;
    private static void check(String name, boolean passed) {
        if (!passed) throw new AssertionError(name);
        System.out.println("PASS " + (++tests) + " " + name);
    }

    private static final class User implements CommandUser {
        boolean allow;
        User(boolean value) { allow = value; }
        public Audience getAudience() { return Audience.empty(); }
        public boolean isPermissionSet(String permission) { return true; }
        public boolean hasPermission(String permission) { return allow && permission.equals("huskhomes.command.home"); }
    }

    private static final class Select extends Command implements TabCompletable {
        String[] received = null;
        CommandUser actor = null;
        Select(List<String> aliases, String usage, HuskHomes homes) { super(aliases, usage, homes); }
        public void execute(CommandUser executor, String[] args) { actor=executor; received=args; }
        public List<String> suggest(CommandUser user, String[] args) { return List.of("homebase","outpost"); }
    }

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        HuskHomes homes=(HuskHomes)Proxy.newProxyInstance(HuskHomes.class.getClassLoader(),new Class<?>[]{HuskHomes.class},(proxy,method,argv)->{
            if ("runAsync".equals(method.getName())) {
                ((Runnable)argv[0]).run();
                return null;
            }
            throw new AssertionError(method.getName());
        });
        var source=new CommandSourceStack(CommandSource.NULL, Vec3.ZERO,Vec2.ZERO,null,0,"tester",Component.literal("tester"),null,null);
        var allowed=new User(true);
        var denied=new User(false);
        var current=new AtomicReference<CommandUser>(allowed);
        var counter=new AtomicInteger();
        var adapter=new NeoForgeCommonCommandAdapter(ignored->current.get());
        var dispatch=new CommandDispatcher<CommandSourceStack>();
        dispatch.register(Commands.literal("tp").executes(ctx -> 59));
        var home=new Select(List.of("home","h","tp"),"[destination]",homes);
        var warp=new Select(List.of("warp"),"",homes);
        var event=new RegisterCommandsEvent(dispatch,Commands.CommandSelection.ALL,null);
        adapter.register(event,List.of(home,warp));
        check("actual NeoForge RegisterCommandsEvent registers common commands",dispatch.getRoot().getChild("home")!=null);
        check("vanilla root command is not replaced",dispatch.execute("tp",source)==59);
        check("collision still has a namespaced historical alias",dispatch.execute("huskhomes:tp depot",source)==1&&Arrays.equals(home.received,new String[]{"depot"}));
        check("primary without arguments preserves empty array",dispatch.execute("home",source)==1&&home.received.length==0);
        check("alias forwards original argument tokens to same common command",dispatch.execute("h one two",source)==1&&Arrays.equals(home.received,new String[]{"one","two"})&&home.actor==allowed);
        check("existing huskhomes namespace remains usable",dispatch.execute("huskhomes:home point",source)==1&&Arrays.equals(home.received,new String[]{"point"}));
        var suggestions=dispatch.getCompletionSuggestions(dispatch.parse("home ho",source)).join().getList();
        check("real Brigadier filters shared upstream tab completion",suggestions.size()==1&&suggestions.getFirst().getText().equals("homebase"));
        check("commands without usage receive no argument child",dispatch.getRoot().getChild("warp").getChild("input")==null);
        var parsed=dispatch.parse("home pending",source);
        current.set(denied);
        check("permission is rechecked between parsing and execution",dispatch.execute(parsed)==0&&Arrays.equals(home.received,new String[]{"point"}));
        try {
            dispatch.execute("home later",source);
            throw new AssertionError("unexpected denied execution");
        } catch (CommandSyntaxException expected) { check("denied users cannot parse a direct alias",true); }
        current.set(null);
        try {
            dispatch.execute("huskhomes:home later",source);
            throw new AssertionError("unresolved source executed");
        } catch (CommandSyntaxException expected) { check("unresolved source is not promoted to console",true); }
        current.set(allowed);
        var revocationAdapter=new NeoForgeCommonCommandAdapter(ignored->counter.incrementAndGet()==1 ? allowed : denied);
        var second=new CommandDispatcher<CommandSourceStack>();
        revocationAdapter.register(new RegisterCommandsEvent(second,Commands.CommandSelection.ALL,null),List.of(home));
        check("second permission resolution fails closed",second.execute("home",source)==0);
    }
}
