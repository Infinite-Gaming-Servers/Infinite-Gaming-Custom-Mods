package dev.igs.recovery;

import java.sql.*;
import java.util.UUID;
import java.util.concurrent.*;
import javax.sql.DataSource;

public final class OpenReservationChecks {
    private static final String EPOCH="fixture-open-epoch-000001";
    private static final UUID PLAYER=UUID.fromString("c74d521e-0d08-450c-a07b-061e5f2463b8");
    private static final UUID UNFUNDED=UUID.fromString("c74d521e-0d08-450c-a07b-061e5f2463b9");
    private static final UUID RACE=UUID.fromString("c74d521e-0d08-450c-a07b-061e5f2463c1");
    private static final UUID FAIL=UUID.fromString("c74d521e-0d08-450c-a07b-061e5f2463c2");
    private static int passed;
    public static void main(String[] args) throws Exception {
        String url="localhost:"+args[0]+"/keys_prod";
        var scope=Maria.verifiedTls(url,"fixture_keys",System.getenv("FIX_KEYS"),args[1]);
        var admin=Maria.verifiedTls(url,"fixture_admin",System.getenv("FIX_ADMIN"),args[1]);
        var credits=new CrateStore(scope,"target");
        var o=new OpenReservation(scope,"target",EPOCH);
        var a=UUID.randomUUID();
        check("unfunded never creates claim",o.reserve(a,PLAYER,"gold").outcome()==OpenReservation.Outcome.UNFUNDED
              && number(scope,"SELECT COUNT(*) FROM virtual_open_attempt")==0);
        credits.grantVirtualKeyOnce("crate-fixture-credit",PLAYER,"normal",2);
        var first=o.reserve(a,PLAYER,"gold");
        check("first owned reservation is recorded",first.outcome()==OpenReservation.Outcome.RESERVED && first.count()==2
              && first.item().equals("minecraft:gold_ingot"));
        check("exact repeat retains one reservation",o.reserve(a,PLAYER,"gold").outcome()==OpenReservation.Outcome.REPLAY
              && number(scope,"SELECT COUNT(*) FROM virtual_open_attempt")==1);
        check("wrong owner cannot read or repeat receipt",o.reserve(a,UNFUNDED,"gold").outcome()==OpenReservation.Outcome.CONFLICT
              && o.reserve(a,UNFUNDED,"gold").item()==null);
        check("wrong crate cannot repurpose attempt",o.reserve(a,PLAYER,"variant").outcome()==OpenReservation.Outcome.CONFLICT);
        check("wrong world cannot read or reserve",refused(() -> new OpenReservation(scope,"shadow",EPOCH).reserve(a,PLAYER,"gold")));
        check("wrong save epoch cannot read or reserve",refused(() -> new OpenReservation(scope,"target","stale-open-epoch-000002").reserve(a,PLAYER,"gold")));
        command(admin,"UPDATE virtual_open_catalog SET reward_count=4 WHERE crate_id='gold'");
        check("old receipt keeps exact original reward",o.reserve(a,PLAYER,"gold").count()==2);
        check("later owned receipt uses newly configured reward",o.reserve(UUID.randomUUID(),PLAYER,"gold").count()==4);
        check("exhausted virtual credit cannot be reserved",o.reserve(UUID.randomUUID(),PLAYER,"gold").outcome()==OpenReservation.Outcome.UNFUNDED);
        credits.grantVirtualKeyOnce("crate-race-credit",RACE,"normal",1);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var start=new CountDownLatch(1);
            var x=pool.submit(() -> {start.await();return o.reserve(UUID.randomUUID(),RACE,"gold").outcome();});
            var y=pool.submit(() -> {start.await();return o.reserve(UUID.randomUUID(),RACE,"gold").outcome();});
            start.countDown();
            var p=x.get(10,TimeUnit.SECONDS);
            var q=y.get(10,TimeUnit.SECONDS);
            check("competing last key reservations have one winner",
                (p==OpenReservation.Outcome.RESERVED && q==OpenReservation.Outcome.UNFUNDED) ||
                (q==OpenReservation.Outcome.RESERVED && p==OpenReservation.Outcome.UNFUNDED));
        } finally { pool.shutdownNow(); }
        credits.grantVirtualKeyOnce("crate-fault-credit",FAIL,"normal",1);
        command(admin,"CREATE TRIGGER fixture_reject_open BEFORE INSERT ON virtual_open_attempt FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='fixture refusal'");
        check("native award could not be assumed after SQL failure",
              refused(() -> o.reserve(UUID.randomUUID(),FAIL,"gold")) && number(scope,"SELECT COUNT(*) FROM virtual_open_attempt")==3);
        command(admin,"DROP TRIGGER fixture_reject_open");
        check("failed reservation leaves intact spendable virtual credit",
              o.reserve(UUID.randomUUID(),FAIL,"gold").outcome()==OpenReservation.Outcome.RESERVED);
        check("no fake completion marker or finalization enabled",number(scope,"SELECT COUNT(*) FROM information_schema.COLUMNS "
                  +"WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='virtual_open_attempt' AND COLUMN_NAME='done'")==0);
        System.out.println(passed+" live virtual reservation checks passed");
    }
    static long number(DataSource ds,String sql) throws SQLException {
        try(var c=ds.getConnection(); var s=c.createStatement(); var r=s.executeQuery(sql)) { r.next(); return r.getLong(1); }
    }
    static void command(DataSource ds,String sql) throws SQLException {
        try(var c=ds.getConnection(); var s=c.createStatement()) {s.executeUpdate(sql);}
    }
    @FunctionalInterface interface Step {void run() throws Exception;}
    static boolean refused(Step s) throws Exception {try{s.run();return false;}catch(SQLException expected){return true;}}
    static void check(String label,boolean ok) {
        if(!ok) throw new AssertionError(label);
        System.out.println("PASS Q"+(++passed)+" "+label);
    }
}
