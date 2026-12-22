package dev.igs.crates.preview;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.*;
import java.util.concurrent.*;
import java.sql.SQLException;
public class KeyCheck {
    public static void main(String[] args) throws Exception {
        if (!KeyCheck.class.desiredAssertionStatus() || !"test".equals(System.getenv("IGS_CRATES_REALM")))
            throw new IllegalStateException("Requires -ea and a disposable test realm");
        var admin = UUID.randomUUID();
        var player = UUID.randomUUID();
        var request = UUID.randomUUID();
        var connect = KeyCommands.class.getDeclaredMethod("connect");
        connect.setAccessible(true);
        try (var service = new KeyCommands<String>((s, permission) -> true, s -> admin, (s,t) -> {}, Runnable::run)) {
            KeyLedger keys = (KeyLedger)connect.invoke(service);
            assert keys.apply(admin,player,"normal",0,null) == 0;
            assert keys.apply(admin,player,"normal",3,request) == 3;
            assert keys.apply(admin,player,"normal",3,request) == 3;
            try {keys.apply(admin,player,"normal",4,request);throw new AssertionError();} catch(SQLException expected) {}
            try {keys.apply(admin,player,"normal",-4,UUID.randomUUID());throw new AssertionError();} catch(IllegalArgumentException expected) {}
            assert keys.apply(admin,player,"normal",-3,UUID.randomUUID()) == 0;
            assert keys.apply(admin,player,"normal",3,request) == 3;
            assert keys.apply(admin,player,"normal",0,null) == 0;
            var id=UUID.randomUUID();
            var workers = Executors.newFixedThreadPool(4);
            try {
                var work=new ArrayList<Future<Integer>>();
                for(int i=0;i<10;i++)work.add(workers.submit(()->keys.apply(admin,player,"normal",1,id)));
                for(var result:work)assert result.get()==1;
            } finally {
                workers.shutdownNow();
            }
            assert keys.apply(admin,player,"normal",0,null) == 1;
            try {
                keys.apply(UUID.randomUUID(), player, "normal", 3, request);
                throw new AssertionError("accepted a different actor");
            } catch (SQLException expected) {}
            try {
                keys.apply(admin, UUID.randomUUID(), "normal", 3, request);
                throw new AssertionError("accepted a different player");
            } catch (SQLException expected) {}
            System.out.println("PASS transaction, replay, balance and concurrency");
        }
        var responses = new LinkedBlockingQueue<String>();
        var dispatcher = new CommandDispatcher<String>();
        java.util.function.BiPredicate<String,CratePermission> access = (source, permission) ->
            source.equals("admin") || source.equals("viewer") && permission == CratePermission.KEY_BALANCE;
        try (var service = new KeyCommands<String>(access, s -> admin,
                (s, message) -> responses.add(message), Runnable::run)) {
            KeyCommands.register(dispatcher.getRoot(), access, () -> service);
            String give = "keys give " + player + " normal ";
            String mutation = give + "2 " + UUID.randomUUID();
            try {
                dispatcher.execute(mutation, "visitor");
                throw new AssertionError("unauthorized grant");
            } catch (CommandSyntaxException expected) {}
            try {
                dispatcher.execute(mutation, "viewer");
                throw new AssertionError("balance-only user granted keys");
            } catch (CommandSyntaxException expected) {}
            for (String invalid : List.of("0", "-1", "1000001")) {
                try {
                    dispatcher.execute(give + invalid + " " + request, "admin");
                    throw new AssertionError("accepted amount " + invalid);
                } catch (CommandSyntaxException expected) {}
            }
            assert dispatcher.execute(give + "1 1-1-1-1-1", "admin") == 0;
            assert responses.remove().startsWith("Use a full");
            for (int i = 0; i < 2; i++) {
                assert dispatcher.execute(mutation, "admin") == 1;
                assert responses.poll(15, TimeUnit.SECONDS).endsWith(": 3");
            }
            assert dispatcher.execute("keys take " + player + " normal 2 " + UUID.randomUUID(), "admin") == 1;
            assert responses.poll(15, TimeUnit.SECONDS).endsWith(": 1");
            assert dispatcher.execute("keys balance " + player + " normal", "viewer") == 1;
            assert "Current balance: 1".equals(responses.poll(15, TimeUnit.SECONDS));
        }
        System.out.println("PASS command access, bounds, UUID, replay, debit and balance");
    }
}
