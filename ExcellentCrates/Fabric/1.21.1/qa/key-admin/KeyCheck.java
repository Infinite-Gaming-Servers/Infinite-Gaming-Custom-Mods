package dev.igs.crates.preview;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.*;
import java.util.concurrent.*;
import java.sql.SQLException;
public class KeyCheck {
    private static void check(CommandDispatcher<String> dispatcher, BlockingQueue<String> responses,
                              String command, String prefix) throws Exception {
        assert dispatcher.execute(command,"admin") == 1 : command;
        var message = responses.poll(15,TimeUnit.SECONDS);
        assert message != null && message.startsWith(prefix) : command + " -> " + message;
    }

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
            var buyer = UUID.randomUUID();
            keys.apply(admin,buyer,"normal",4,UUID.randomUUID());
            var ledger = new OpeningLedger(keys);
            var buy = UUID.randomUUID();
            var offer = new OpeningLedger.Offer("test","normal",1,2,3600,n -> "diamond/" + n);
            var result = ledger.reserve(buyer,buy,offer,null);
            assert result.outcome().equals("diamond/1");
            assert new OpeningLedger(keys).reserve(buyer,buy,offer,null).equals(result);
            assert keys.apply(admin,buyer,"normal",0,null) == 3;
            try {
                ledger.reserve(buyer,UUID.randomUUID(),new OpeningLedger.Offer("test","normal",1,2,3600,n -> ""),null);
                throw new AssertionError("invalid reward");
            } catch (IllegalArgumentException expected) {}
            assert keys.apply(admin,buyer,"normal",0,null) == 3;
            var issue = new OpeningLedger.Offer(null,"normal",1,0,0,null);
            var token = ledger.reserve(buyer,UUID.randomUUID(),issue,null);
            var serial = UUID.fromString(token.outcome().split("/")[2]);
            try {
                ledger.reserve(player,UUID.randomUUID(),offer,serial);
                throw new AssertionError("foreign voucher");
            } catch (IllegalArgumentException expected) {}
            assert ledger.reserve(buyer,UUID.randomUUID(),offer,serial).outcome().equals("diamond/2");
            try {
                ledger.reserve(buyer,UUID.randomUUID(),new OpeningLedger.Offer("other","normal",1,0,0,n -> "test"),serial);
                throw new AssertionError("voucher replay");
            } catch (IllegalArgumentException expected) {}
            try {
                ledger.reserve(buyer,UUID.randomUUID(),offer,null);
                throw new AssertionError("limit exceeded");
            } catch (IllegalArgumentException expected) {}
            assert keys.apply(admin,buyer,"normal",0,null) == 2;
            var attempt = UUID.randomUUID();
            assert ledger.begin(buyer,buy,attempt).outcome().equals("diamond/1");
            try {
                new OpeningLedger(keys).begin(buyer,buy,UUID.randomUUID());
                throw new AssertionError("duplicate claim");
            } catch (IllegalArgumentException expected) {}
            ledger.finish(buyer,buy,attempt,false);
            var retry = UUID.randomUUID();
            ledger.begin(buyer,buy,retry);
            try {
                ledger.finish(buyer,buy,attempt,true);
                throw new AssertionError("stale claim completion");
            } catch (IllegalArgumentException expected) {}
            ledger.finish(buyer,buy,retry,true);
            assert ledger.inbox(buyer).size() == 2;
            assert ledger.reserve(buyer,buy,offer,null).state().equals("DELIVERED");
            System.out.println("PASS opening rollback, replay, limits, voucher ownership, redemption and claim recovery");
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
            var unit = new UpstreamCatalogue.Picture("minecraft:diamond",2);
            var prize = new UpstreamCatalogue.Reward("prize","normal",1,List.of(unit),unit,false,true);
            var gate = new UpstreamCatalogue.Gate(new UpstreamCatalogue.Key("normal","Normal"),1);
            var price = new UpstreamCatalogue.Price("One",Optional.empty(),List.of(gate));
            var steps = new UpstreamCatalogue.ConfiguredMilestones(true,List.of(new UpstreamCatalogue.Milestone(2,prize)));
            var extra = new UpstreamCatalogue.Gate(new UpstreamCatalogue.Key("bonus","Bonus"),2);
            var physicalGate = new UpstreamCatalogue.Gate(new UpstreamCatalogue.Key("normal","Normal",true),1);
            var physicalPrice = new UpstreamCatalogue.Price("Legacy",Optional.empty(),List.of(physicalGate));
            var compound = new UpstreamCatalogue.Price("Double",Optional.empty(),List.of(gate,extra));
            var crate = new UpstreamCatalogue.Crate("test","Test",Optional.of(gate),0,0,
                List.of(new UpstreamCatalogue.Odds(prize,1)),steps,Map.of("normal",1.0),Optional.empty(),List.of(price,compound,physicalPrice));
            var ctor = UpstreamCatalogue.class.getDeclaredConstructor(Map.class);
            ctor.setAccessible(true);
            var catalogue = ctor.newInstance(Map.of("test",crate));
            var held = new java.util.concurrent.atomic.AtomicReference<>("");
            var space = new java.util.concurrent.atomic.AtomicBoolean(false);
            var items = new LinkedBlockingQueue<String>();
            new PlayCommands<String>(() -> service, () -> catalogue, "admin"::equals, s -> held.get(), s -> held.set(""),
                (s,item) -> space.get() && items.add(item)).register(dispatcher.getRoot());
            assert dispatcher.execute("play open test " + UUID.randomUUID() + " 3","admin") == 0;
            assert responses.remove().startsWith("Check the UUID");
            UUID withdraw = UUID.randomUUID();
            UUID purchase = UUID.randomUUID();
            UUID physical = UUID.randomUUID();
            check(dispatcher,responses,"keys give " + admin + " normal 2 " + UUID.randomUUID(),"Balance after");
            check(dispatcher,responses,"play open test " + purchase + " 1","READY");
            check(dispatcher,responses,"play claim " + purchase,"Delivery retained");
            check(dispatcher,responses,"play inbox",purchase.toString());
            space.set(true);
            check(dispatcher,responses,"play claim " + purchase,"Delivered");
            assert items.remove().equals("minecraft:diamond/2");
            check(dispatcher,responses,"play claim " + purchase,"Refused");
            check(dispatcher,responses,"play withdraw normal " + withdraw,"READY");
            check(dispatcher,responses,"play claim " + withdraw,"Delivered");
            String hook = "IGS Key normal " + items.remove().split("/")[2];
            held.set(hook);
            check(dispatcher,responses,"play physical test " + physical + " 3","READY");
            assert held.get().isEmpty();
            held.set(hook);
            check(dispatcher,responses,"play physical test " + UUID.randomUUID() + " 1","Refused");
            check(dispatcher,responses,"play claim " + physical,"Delivered");
            assert items.remove().equals("minecraft:diamond/2,minecraft:diamond/2");
            check(dispatcher,responses,"play inbox","No pending");
            assert items.isEmpty();
            var combined = UUID.randomUUID();
            check(dispatcher,responses,"keys give " + admin + " normal 1 " + UUID.randomUUID(),"Balance after");
            assert dispatcher.execute("play open test " + combined,"admin") == 0;
            assert responses.remove().startsWith("Check the UUID");
            check(dispatcher,responses,"play open test " + combined + " 2","Refused");
            check(dispatcher,responses,"keys balance " + admin + " normal","Current balance: 1");
            check(dispatcher,responses,"keys give " + admin + " bonus 2 " + UUID.randomUUID(),"Balance after");
            check(dispatcher,responses,"play open test " + combined + " 2","READY");
            check(dispatcher,responses,"play open test " + combined + " 2","READY");
            check(dispatcher,responses,"play open test " + combined + " 1","Refused");
            check(dispatcher,responses,"keys balance " + admin + " normal","Current balance: 0");
            check(dispatcher,responses,"keys balance " + admin + " bonus","Current balance: 0");
            System.out.println("PASS compound rollback, explicit choice and replay");
            System.out.println("PASS virtual and physical command flow, full inventory, milestone and copied key");
        }
        System.out.println("PASS command access, bounds, UUID, replay, debit and balance");
    }
}
