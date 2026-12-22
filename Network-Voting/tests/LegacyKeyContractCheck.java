// SPDX-License-Identifier: GPL-3.0-only
package dev.igs.recovery;

import java.sql.*;
import java.util.UUID;
import javax.sql.DataSource;

/** Called only by the isolated, generated-database fixture; no player/session is created. */
public final class LegacyKeyContractCheck {
    private static DataSource keys, votes, admin;
    private static final String OLD = "Promo.V1";
    private static void check(String label, boolean ok) {
        if (!ok) throw new AssertionError(label); System.out.println("PASS "+label);
    }
    private static void exec(String sql,Object... values) throws SQLException {
        try (var c=admin.getConnection();var p=c.prepareStatement(sql)) {
            for (int i=0;i<values.length;i++) p.setObject(i+1,values[i]);p.executeUpdate();
        }
    }
    private static long query(String sql,Object... values) throws SQLException {
        try (var c=admin.getConnection();var p=c.prepareStatement(sql)) {
            for (int i=0;i<values.length;i++) p.setObject(i+1,values[i]);
            try(var r=p.executeQuery()){if(!r.next())throw new AssertionError("missing row");return r.getLong(1);}
        }
    }
    private static UUID historical(UUID player) throws SQLException {
        var id=UUID.randomUUID();
        exec("INSERT INTO votes_fixture.vote_delivery(id,service,account,voted_at_ms,player,destination,key_id,quantity) VALUES(?,?,?,?,?,?,?,?)",
            CrateStore.uuid(id),"fixture",id.toString().replace("-",""),1L,CrateStore.uuid(player),"target",OLD,3);
        return id;
    }
    private static long done(UUID id) throws SQLException {
        return query("SELECT COUNT(*) FROM votes_fixture.vote_delivery WHERE id=? AND delivered_at IS NOT NULL",CrateStore.uuid(id));
    }
    public static void main(String[] args) throws Exception {
        if (args.length!=2 || !args[0].matches("[0-9]{1,5}")) throw new IllegalArgumentException("fixture port and CA required");
        String host="localhost:"+args[0]+"/";
        keys=Maria.verifiedTls(host+"keys_fixture","fixture_keys",System.getenv("FIX_KEYS"),args[1]);
        votes=Maria.verifiedTls(host+"votes_fixture","fixture_votes",System.getenv("FIX_VOTES"),args[1]);
        admin=Maria.verifiedTls(host+"keys_fixture","fixture_admin",System.getenv("FIX_ADMIN"),args[1]);
        var ledger=new VoteLedger(votes,"igs");var store=new CrateStore(keys,"target");var worker=new DeliveryWorker(ledger,store,"target");
        var a=UUID.randomUUID();var b=UUID.randomUUID();var c=UUID.randomUUID();var d=UUID.randomUUID();
        ledger.verifyReady();store.verifyReady();
        exec("INSERT INTO virtual_key_catalog VALUES(?),(?)",OLD,"promo_v1");
        boolean denied=false;
        try {ledger.enqueue("listing","player",22L,a,"target",OLD,3);} catch(IllegalArgumentException ex){denied=true;}
        check("new-unusable-key-rejected-before-queue",denied && query("SELECT COUNT(*) FROM votes_fixture.vote_delivery")==0);
        var legacy=historical(a);
        check("unissued-legacy-key-conflicts-on-bridge",worker.deliverOne(a,30)==DeliveryWorker.Result.CONFLICT);
        check("unissued-legacy-neither-acked-nor-renamed",done(legacy)==0 &&
            query("SELECT COUNT(*) FROM vote_key_receipt")==0 && query("SELECT COUNT(*) FROM virtual_key_balance")==0 &&
            query("SELECT COUNT(*) FROM votes_fixture.vote_delivery WHERE id=? AND key_id=?",CrateStore.uuid(legacy),OLD)==1);
        var issued=historical(b);
        exec("INSERT INTO vote_key_receipt VALUES(?,?,?,?)",issued.toString(),CrateStore.uuid(b),OLD,3);
        exec("INSERT INTO virtual_key_balance VALUES(?,?,?)",CrateStore.uuid(b),OLD,3);
        check("committed-legacy-receipt-can-finish-old-ack",worker.deliverOne(b,30)==DeliveryWorker.Result.DELIVERED && done(issued)==1);
        check("legacy-replay-does-not-mint-again",store.grantVirtualKeyOnce(issued.toString(),b,OLD,3)==CrateStore.KeyGrant.REPLAY &&
            query("SELECT quantity FROM virtual_key_balance WHERE player=? AND key_id=?",CrateStore.uuid(b),OLD)==3);
        check("mismatched-legacy-owner-gets-no-replay",store.grantVirtualKeyOnce(issued.toString(),c,OLD,3)==CrateStore.KeyGrant.DELIVERY_CONFLICT);
        check("mismatched-legacy-quantity-gets-no-replay",store.grantVirtualKeyOnce(issued.toString(),b,OLD,4)==CrateStore.KeyGrant.DELIVERY_CONFLICT);
        check("different-key-cannot-adopt-legacy-receipt",store.grantVirtualKeyOnce(issued.toString(),b,"promo_v1",3)==CrateStore.KeyGrant.DELIVERY_CONFLICT);
        var mismatch=historical(d);exec("INSERT INTO vote_key_receipt VALUES(?,?,?,?)",mismatch.toString(),CrateStore.uuid(b),OLD,3);
        check("legacy-conflict-never-acknowledged",worker.deliverOne(d,30)==DeliveryWorker.Result.CONFLICT && done(mismatch)==0);
        var fresh=ledger.enqueue("listing","player",22L,c,"target","promo_v1",3);
        check("literal-supported-key-delivers",worker.deliverOne(c,30)==DeliveryWorker.Result.DELIVERED && done(fresh)==1);
        check("catalogue-not-implicit-from-syntax",query("SELECT COUNT(*) FROM virtual_key_catalog WHERE key_id='not_registered'")==0);
        boolean unregistered=false;
        try { store.grantVirtualKeyOnce(UUID.randomUUID().toString(),c,"not_registered",1);}
        catch(SQLIntegrityConstraintViolationException ex){unregistered=true;}
        check("unregistered-valid-id-writes-no-receipt",unregistered && query("SELECT COUNT(*) FROM vote_key_receipt WHERE key_id='not_registered'")==0);
        check("valid-replay-uses-original-denomination",ledger.enqueue("listing","PLAYER",22L,c,"target","promo_v1",3).equals(fresh) &&
            worker.deliverOne(c,30)==DeliveryWorker.Result.EMPTY &&
            query("SELECT quantity FROM virtual_key_balance WHERE player=? AND key_id=?",CrateStore.uuid(c),"promo_v1")==3);
        check("no-aliased-credit-created",query("SELECT COUNT(*) FROM virtual_key_balance WHERE player=? AND key_id=?",CrateStore.uuid(b),"promo_v1")==0);
    }
}
