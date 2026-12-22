// SPDX-License-Identifier: GPL-3.0-only
package dev.igs.recovery;

import java.sql.*;
import java.util.*;
import javax.sql.DataSource;

/** Two-process durable hold tests. Only called by the disposable loopback harness. */
public final class HoldChecks {
    private static final String OLD="Promo.V1";
    private static DataSource fixture,keys,votes,health;
    private static VoteLedger ledger;
    private static DeliveryWorker worker;
    private static final String DB="votes_fixture.";
    private static byte[] bytes(UUID u) { return CrateStore.uuid(u); }
    private static void check(String n,boolean ok) { if(!ok) throw new AssertionError(n);System.out.println("PASS "+n); }
    private static void bind(PreparedStatement p,Object... v) throws SQLException {
        for(int i=0;i<v.length;i++) p.setObject(i+1,v[i]);
    }
    private static void put(String sql,Object... v) throws SQLException {
        try(var c=fixture.getConnection();var p=c.prepareStatement(sql)){bind(p,v);p.executeUpdate();}
    }
    private static String val(String sql,Object... v) throws SQLException {
        try(var c=fixture.getConnection();var p=c.prepareStatement(sql)) {
            bind(p,v);try(var r=p.executeQuery()){if(!r.next())throw new AssertionError("Expected row");return r.getString(1);}
        }
    }
    private static long num(String sql,Object... v) throws SQLException {return Long.parseLong(val(sql,v));}
    private static UUID historical(UUID player,String account,String key) throws SQLException {
        var id=UUID.randomUUID();
        put("INSERT INTO "+DB+"vote_delivery(id,service,account,voted_at_ms,player,destination,key_id,quantity) VALUES(?,?,?,?,?,?,?,?)",
            bytes(id),"fixture",account,1L,bytes(player),"target",key,2);
        return id;
    }
    private static int count(VoteLedger.HoldReason why) throws SQLException {
        return HoldStatusMain.counts(health,"igs").get(why).intValue();
    }
    private static void before() throws Exception {
        ledger.verifyClaimReady();
        check("migration-preserves-preexisting-vote",num("SELECT COUNT(*) FROM "+DB+"vote_delivery WHERE account='pre_upgrade' AND delivered_at IS NULL")==1);
        check("new-hold-table-empty",HoldStatusMain.counts(health,"igs").values().stream().allMatch(n->n==0));
        var a=UUID.randomUUID();var b=UUID.randomUUID();var c=UUID.randomUUID();var d=UUID.randomUUID();
        var bad=historical(a,"historical",OLD);
        var valid=ledger.enqueue("fixture","newer",2L,a,"target","normal",1);
        check("unsupported-grant-durably-held",worker.deliverOne(a,5)==DeliveryWorker.Result.CONFLICT &&
            count(VoteLedger.HoldReason.UNSUPPORTED_ID)==1 && num("SELECT COUNT(*) FROM vote_key_receipt")==0);
        check("later-valid-vote-not-starved",worker.deliverOne(a,5)==DeliveryWorker.Result.DELIVERED &&
            num("SELECT COUNT(*) FROM "+DB+"vote_delivery WHERE id=? AND delivered_at IS NOT NULL",bytes(valid))==1);
        var removed=ledger.enqueue("fixture","missing",3L,b,"target","missing",1);
        check("valid-id-absent-from-catalogue-is-not-transient",worker.deliverOne(b,5)==DeliveryWorker.Result.CONFLICT &&
            count(VoteLedger.HoldReason.MISSING_CATALOGUE_KEY)==1);
        put("INSERT INTO virtual_key_catalog VALUES(?)","missing");
        var delayedWriter=new CrateStore(keys,"target");
        check("overdue-realm-writer-cannot-mint-after-key-is-readded",delayedWriter.grantVirtualKeyOnce(removed.toString(),b,"missing",1)
            ==CrateStore.KeyGrant.MISSING_CATALOGUE_KEY && num("SELECT COUNT(*) FROM virtual_key_balance WHERE key_id='missing'")==0);
        check("changed-binding-cannot-adopt-realm-refusal",delayedWriter.grantVirtualKeyOnce(removed.toString(),b,"normal",1)==CrateStore.KeyGrant.DELIVERY_CONFLICT);
        var clash=historical(c,"wrong_receipt","normal");
        put("INSERT INTO vote_key_receipt VALUES(?,?,?,?)",clash.toString(),bytes(b),"normal",2);
        check("conflicting-receipt-has-own-diagnostic",worker.deliverOne(c,5)==DeliveryWorker.Result.CONFLICT &&
            count(VoteLedger.HoldReason.RECEIPT_CONFLICT)==1);
        var already=historical(d,"already_committed",OLD);
        put("INSERT INTO virtual_key_catalog VALUES(?)",OLD);
        put("INSERT INTO virtual_key_balance VALUES(?,?,?)",bytes(d),OLD,2);
        put("INSERT INTO vote_key_receipt VALUES(?,?,?,?)",already.toString(),bytes(d),OLD,2);
        check("preexisting-exact-receipt-ack-no-hold-no-new-key",worker.deliverOne(d,5)==DeliveryWorker.Result.DELIVERED &&
            num("SELECT quantity FROM virtual_key_balance WHERE player=? AND key_id=?",bytes(d),OLD)==2 &&
            num("SELECT COUNT(*) FROM "+DB+"vote_key_hold WHERE delivery_id=?",bytes(already))==0);
        check("wrong-network-health-is-unknown-not-zero",badScope());
        var f=UUID.randomUUID();var id=ledger.enqueue("fixture","fence",4L,f,"target","normal",1);
        var stale=ledger.lease(f,"target",1).orElseThrow();
        Thread.sleep(1250);
        var next=ledger.lease(f,"target",30).orElseThrow();
        check("stale-token-cannot-hold-successor",!ledger.hold(id,stale.token(),"target",VoteLedger.HoldReason.UNSUPPORTED_ID));
        check("wrong-realm-cannot-hold-active-token",!ledger.hold(id,next.token(),"other",VoteLedger.HoldReason.UNSUPPORTED_ID));
        check("already-held-cannot-ack-current-token",ledger.hold(id,next.token(),"target",VoteLedger.HoldReason.RECEIPT_CONFLICT) &&
            ledger.acknowledge(id,next.token(),"target")==VoteLedger.Ack.REFUSED);
        check("hold-not-rewritten-by-repeat",!ledger.hold(id,next.token(),"target",VoteLedger.HoldReason.MISSING_CATALOGUE_KEY) &&
            count(VoteLedger.HoldReason.RECEIPT_CONFLICT)==2);
        boolean readOnly=false,noIdentities=false;
        try(var h=health.getConnection();var s=h.createStatement()){s.execute("DELETE FROM vote_key_hold WHERE 1=0");}
        catch(SQLException e){readOnly=e.getErrorCode()==1142 || e.getErrorCode()==1143;}
        try(var h=health.getConnection();var s=h.createStatement()){s.execute("SELECT player FROM vote_delivery LIMIT 0");}
        catch(SQLException e){noIdentities=e.getErrorCode()==1142 || e.getErrorCode()==1143;}
        check("report-principal-denied-both-mutations-and-player-data",readOnly&&noIdentities);
        var g=UUID.randomUUID();ledger.enqueue("fixture","wrong_realm_config",5L,g,"target","normal",1);
        var wrongWorker=new DeliveryWorker(ledger,new CrateStore(keys,"other"),"other");
        check("empty-other-destination-cannot-inspect-or-hold-target",wrongWorker.deliverOne(g,5)==DeliveryWorker.Result.EMPTY);
        var unavailable=new DeliveryWorker(ledger,new CrateStore(health,"target"),"target");
        boolean refused=false;
        try{unavailable.deliverOne(g,1);}catch(SQLException e){refused=true;}
        check("unavailable-catalogue-authority-does-not-park-vote",refused &&
            num("SELECT COUNT(*) FROM "+DB+"vote_key_hold")==4);
        // Stop between the realm transaction and the ledger transaction. The next process must not
        // mint even if the exact spelling becomes registered while there is no ledger hold yet.
        var interrupted=UUID.randomUUID();var entry=ledger.enqueue("fixture","interrupted",6L,interrupted,"target","absent_then_added",1);
        var lease=ledger.lease(interrupted,"target",1).orElseThrow();
        check("realm-refusal-durable-before-ledger-mark",entry.equals(lease.deliveryId()) &&
            new CrateStore(keys,"target").grantVirtualKeyOnce(entry.toString(),interrupted,lease.keyId(),1)==CrateStore.KeyGrant.MISSING_CATALOGUE_KEY &&
            num("SELECT COUNT(*) FROM vote_missing_key_fence WHERE delivery_id=?",entry.toString())==1 &&
            num("SELECT COUNT(*) FROM "+DB+"vote_key_hold WHERE delivery_id=?",bytes(entry))==0);
        put("INSERT INTO virtual_key_catalog VALUES(?)","absent_then_added");
        check("held-rewards-have-no-ack-or-debit",num("SELECT COUNT(*) FROM "+DB+"vote_delivery WHERE id IN (?,?) AND delivered_at IS NOT NULL",bytes(bad),bytes(removed))==0);
    }
    private static boolean badScope() throws SQLException {
        try { HoldStatusMain.counts(health,"other");return false; }
        catch(HoldStatusMain.ScopeMismatch expected){return true;}
    }
    private static UUID fromHex(String value) {
        var b=java.nio.ByteBuffer.wrap(HexFormat.of().parseHex(value));
        return new UUID(b.getLong(),b.getLong());
    }
    private static void after() throws Exception {
        check("network-holds-survive-db-and-jvm-restart",count(VoteLedger.HoldReason.UNSUPPORTED_ID)==1 &&
            count(VoteLedger.HoldReason.MISSING_CATALOGUE_KEY)==1 && count(VoteLedger.HoldReason.RECEIPT_CONFLICT)==2);
        for(String name:List.of("historical","missing","wrong_receipt","fence")) {
            var player=fromHex(val("SELECT HEX(player) FROM "+DB+"vote_delivery WHERE account=?",name));
            check("no-release-after-expiry-restart-"+name,worker.deliverOne(player,5)==DeliveryWorker.Result.EMPTY);
        }
        check("catalogue-readdition-does-not-auto-credit",num("SELECT COUNT(*) FROM virtual_key_balance WHERE key_id IN ('missing','normal')")==1);
        var g=fromHex(val("SELECT HEX(player) FROM "+DB+"vote_delivery WHERE account='wrong_realm_config'"));
        check("transient-failure-remains-deliverable-after-recovery",worker.deliverOne(g,5)==DeliveryWorker.Result.DELIVERED);
        var paused=fromHex(val("SELECT HEX(player) FROM "+DB+"vote_delivery WHERE account='interrupted'"));
        check("split-store-restart-reconciles-refusal-not-credit",worker.deliverOne(paused,5)==DeliveryWorker.Result.CONFLICT &&
            count(VoteLedger.HoldReason.MISSING_CATALOGUE_KEY)==2 && num("SELECT COUNT(*) FROM virtual_key_balance WHERE key_id='absent_then_added'")==0 &&
            num("SELECT COUNT(*) FROM "+DB+"vote_delivery WHERE account='interrupted' AND delivered_at IS NOT NULL")==0);
        check("receipt-replay-never-inflated-by-restart",num("SELECT SUM(quantity) FROM virtual_key_balance WHERE key_id=?",OLD)==2);
    }
    public static void main(String[] args) throws Exception {
        if(args.length!=3 || !args[0].matches("[0-9]{1,5}")) throw new IllegalArgumentException();
        String host="localhost:"+args[0]+"/";
        fixture=Maria.verifiedTls(host+"keys_fixture","fixture_admin",System.getenv("FIX_ADMIN"),args[1]);
        votes=Maria.verifiedTls(host+"votes_fixture","fixture_votes",System.getenv("FIX_VOTES"),args[1]);
        keys=Maria.verifiedTls(host+"keys_fixture","fixture_keys",System.getenv("FIX_KEYS"),args[1]);
        health=Maria.verifiedTls(host+"votes_fixture","fixture_health",System.getenv("FIX_HEALTH"),args[1]);
        ledger=new VoteLedger(votes,"igs"); worker=new DeliveryWorker(ledger,new CrateStore(keys,"target"),"target");
        if(args[2].equals("before")) before(); else if(args[2].equals("after")) after(); else throw new IllegalArgumentException();
    }
}
