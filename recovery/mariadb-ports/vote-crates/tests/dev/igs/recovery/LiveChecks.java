package dev.igs.recovery;

import javax.sql.DataSource;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

public final class LiveChecks {
    @FunctionalInterface interface Step { void run() throws Exception; }
    static int passed;
    static void check(String name, boolean ok) {
        if (!ok) throw new AssertionError(name);
        System.out.println("PASS " + (++passed) + " " + name);
    }
    static boolean sqlRefused(Step action) throws Exception {
        try { action.run(); return false; } catch (SQLException expected) { return true; }
    }
    static long number(DataSource ds, String sql) throws SQLException {
        try (var c = ds.getConnection(); var s = c.createStatement(); var r = s.executeQuery(sql)) {
            if (!r.next()) throw new SQLException("No verification result");
            return r.getLong(1);
        }
    }
    public static void main(String[] args) throws Exception {
        String endpoint = "localhost:" + args[0] + "/";
        DataSource ks = Maria.verifiedTls(endpoint+"keys_prod","fixture_keys",System.getenv("FIX_KEYS"),args[1]);
        DataSource vs = Maria.verifiedTls(endpoint+"votes_prod","fixture_votes",System.getenv("FIX_VOTES"),args[1]);
        DataSource admin = Maria.verifiedTls(endpoint+"votes_prod","fixture_admin",System.getenv("FIX_ADMIN"),args[1]);
        var keys = new CrateStore(ks,"target");
        var queue = new VoteLedger(vs,"igs");
        UUID one = UUID.fromString("c74d521e-0d08-450c-a07b-061e5f2463a5");
        UUID two = UUID.fromString("c74d521e-0d08-450c-a07b-061e5f2463a6");
        try (var c = ks.getConnection()) {
            check("real MariaDB 11.8.9", c.getMetaData().getDatabaseProductVersion().startsWith("11.8.9"));
        }
        check("certificate hostname enforced", sqlRefused(() -> Maria.verifiedTls("127.0.0.1:"+args[0]+"/keys_prod",
                  "fixture_keys",System.getenv("FIX_KEYS"),args[1]).getConnection()));
        check("wrong schema realm refused", sqlRefused(() -> new CrateStore(ks,"other").grantVirtualKeyOnce("r0",one,"normal",1)));
        check("first grant", keys.grantVirtualKeyOnce("r1",one,"normal",2)==CrateStore.KeyGrant.GRANTED);
        check("exact replay no second credit", keys.grantVirtualKeyOnce("r1",one,"normal",2)==CrateStore.KeyGrant.REPLAY
              && number(ks,"SELECT SUM(quantity) FROM virtual_key_balance")==2);
        check("wrong player conflict", keys.grantVirtualKeyOnce("r1",two,"normal",2)==CrateStore.KeyGrant.DELIVERY_CONFLICT);
        check("changed amount conflict", keys.grantVirtualKeyOnce("r1",one,"normal",3)==CrateStore.KeyGrant.DELIVERY_CONFLICT);
        check("unprovisioned key rolls back receipt", sqlRefused(() -> keys.grantVirtualKeyOnce("r2",one,"missing",1))
              && number(ks,"SELECT COUNT(*) FROM vote_key_receipt")==1);
        check("overflow cancels receipt and balance", sqlRefused(() -> keys.grantVirtualKeyOnce("r2",one,"normal",Integer.MAX_VALUE))
              && number(ks,"SELECT COUNT(*) FROM vote_key_receipt")==1 && number(ks,"SELECT SUM(quantity) FROM virtual_key_balance")==2);
        try (var workers = new AutoCloseExecutor()) {
            var start = new CountDownLatch(1);
            Callable<CrateStore.KeyGrant> worker = () -> { start.await(); return keys.grantVirtualKeyOnce("race",one,"normal",1); };
            var f = workers.pool.submit(worker); var g = workers.pool.submit(worker); start.countDown();
            check("concurrent grant and replay serialize", Set.of(f.get(10,TimeUnit.SECONDS),g.get(10,TimeUnit.SECONDS))
                    .equals(Set.of(CrateStore.KeyGrant.GRANTED,CrateStore.KeyGrant.REPLAY)));
        }
        UUID vote = queue.enqueue("site","Player",1000,one,"realm-a","normal",2);
        check("vote retry holds original ID and destination", vote.equals(queue.enqueue("site","PLAYER",1000,one,"realm-b","normal",2))
              && queue.lease(one,"realm-b",30).isEmpty());
        check("incompatible identity refused", sqlRefused(() -> queue.enqueue("site","player",1000,two,"realm-a","normal",2)));
        var l = queue.lease(one,"realm-a",1).orElseThrow();
        check("active lease excludes other worker", queue.lease(one,"realm-a",30).isEmpty());
        check("wrong destination cannot ack", queue.acknowledge(vote,l.token(),"realm-b")==VoteLedger.Ack.REFUSED);
        check("first durable Crates credit", keys.grantVirtualKeyOnce(vote.toString(),one,l.keyId(),l.amount())==CrateStore.KeyGrant.GRANTED);
        Thread.sleep(1150);
        check("expired ack refused", queue.acknowledge(vote,l.token(),"realm-a")==VoteLedger.Ack.REFUSED);
        var fresh = new VoteLedger(vs,"igs").lease(one,"realm-a",30).orElseThrow();
        check("new worker sees same delivery and fresh token", fresh.deliveryId().equals(vote) && !fresh.token().equals(l.token()));
        check("post-credit retry does not increase balance", keys.grantVirtualKeyOnce(vote.toString(),one,fresh.keyId(),fresh.amount())==CrateStore.KeyGrant.REPLAY
              && number(ks,"SELECT SUM(quantity) FROM virtual_key_balance")==5);
        check("superseded token refused", queue.acknowledge(vote,l.token(),"realm-a")==VoteLedger.Ack.REFUSED);
        check("right receipt acknowledged once", queue.acknowledge(vote,fresh.token(),"realm-a")==VoteLedger.Ack.CONFIRMED
              && queue.acknowledge(vote,fresh.token(),"realm-a")==VoteLedger.Ack.REPLAY);
        check("acknowledged receipt cannot lease", queue.lease(one,"realm-a",30).isEmpty());
        check("distinct principal cannot query other schema", sqlRefused(() -> number(vs,"SELECT COUNT(*) FROM keys_prod.vote_key_receipt")));
        check("wrong network sentinel refused", sqlRefused(() -> new VoteLedger(vs,"wrong").lease(one,"realm-a",5)));
        try (var c = admin.getConnection(); var q = c.createStatement()) {
            q.executeUpdate("ALTER TABLE vote_delivery ENGINE=MyISAM");
            check("nontransactional table refuses new intake", sqlRefused(() -> queue.enqueue("site","player",2000,one,"realm-a","normal",2)));
            q.executeUpdate("ALTER TABLE vote_delivery ENGINE=InnoDB");
            q.executeUpdate("SET GLOBAL innodb_flush_log_at_trx_commit=2");
            check("unsafe durable setting refuses both writers", sqlRefused(() -> keys.grantVirtualKeyOnce("r3",one,"normal",1))
                && sqlRefused(() -> queue.enqueue("site","player",2000,one,"realm-a","normal",2)));
            q.executeUpdate("SET GLOBAL innodb_flush_log_at_trx_commit=1");
        }
        check("durability restored without spurious prior grant",
              keys.grantVirtualKeyOnce("r3",one,"normal",1)==CrateStore.KeyGrant.GRANTED
              && number(ks,"SELECT SUM(quantity) FROM virtual_key_balance")==6);
        System.out.println(passed + " passed");
    }
    static final class AutoCloseExecutor implements AutoCloseable {
        final ExecutorService pool = Executors.newFixedThreadPool(2);
        @Override public void close() { pool.shutdownNow(); }
    }
}
