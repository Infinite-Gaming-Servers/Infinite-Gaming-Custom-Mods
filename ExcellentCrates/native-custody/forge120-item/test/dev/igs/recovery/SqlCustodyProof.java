package dev.igs.recovery;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import static dev.igs.recovery.ItemCostProof.*;
import static dev.igs.recovery.ItemCostProof.Result.*;
import static dev.igs.recovery.ForgeItemWitness.*;
import static dev.igs.recovery.DetachedFixture.*;

/** Isolated ledger only. Observation and terminal records are detached QA, not live or native authorization. */
public final class SqlCustodyProof {
    static final Path WORLD=Path.of(System.getenv("QUAL_WORLD"));
    private static void ok(String name,boolean value){
        if(!value)throw new AssertionError(name);System.out.println("PASS M "+name);
    }
    static DataSource db(String schema,String user,String secret){
        return Maria.verifiedTls("localhost:"+System.getenv("SLOT_PORT")+"/"+schema,user,System.getenv(secret),System.getenv("SLOT_CA"));
    }
    private interface Sql {void run()throws SQLException;}
    static boolean denies(Sql action,int... codes)throws SQLException{
        try{action.run();return false;}catch(SQLException no){
            for(int n:codes)if(no.getErrorCode()==n)return true;
            throw no;
        }
    }
    static int count(DataSource d,String table)throws SQLException{
        try(var c=d.getConnection();var q=c.createStatement();var r=q.executeQuery("SELECT COUNT(*) FROM "+table)){
            if(!r.next())throw new SQLException("Missing table row count");return r.getInt(1);
        }
    }
    static void exec(DataSource d,String sql)throws SQLException{
        try(var c=d.getConnection();var q=c.createStatement()){q.executeUpdate(sql);}
    }
    static void approve(DataSource d,Quote q)throws SQLException{
        try(var c=d.getConnection();var p=c.prepareStatement("INSERT INTO "+AUTH+"item_admit(attempt,binding) VALUES(?,UNHEX(?))")){
            p.setBytes(1,id(q.attempt()));p.setString(2,q.binding());
            if(p.executeUpdate()!=1)throw new SQLException("Approval did not append");
        }
    }
    static void observe(DataSource d,Observed o)throws SQLException{
        try(var c=d.getConnection();var p=c.prepareStatement("INSERT INTO "+AUTH+"item_observed(attempt,binding,primary_bytes,backup_bytes) VALUES(?,UNHEX(?),UNHEX(?),UNHEX(?))")){
            p.setBytes(1,id(o.quote().attempt()));p.setString(2,o.quote().binding());p.setString(3,o.primary());p.setString(4,o.backup());
            if(p.executeUpdate()!=1)throw new SQLException("Observation did not append");
        }
    }
    static boolean protectedExact(DataSource d,Observed o)throws SQLException{
        try(var c=d.getConnection();var p=c.prepareStatement("SELECT LOWER(HEX(binding)),LOWER(HEX(primary_bytes)),LOWER(HEX(backup_bytes)) FROM "+AUTH+"item_observed WHERE attempt=?")){
            p.setBytes(1,id(o.quote().attempt()));
            try(var t=p.executeQuery()){
                return t.next()&&o.quote().binding().equals(t.getString(1))&&o.primary().equals(t.getString(2))
                    &&o.backup().equals(t.getString(3))&&!t.next();
            }
        }
    }
    private static boolean noCustodyPair(DataSource d)throws SQLException{return count(d,"item_receipt")==0&&count(d,AUTH+"item_receipt")==0;}
    private static boolean oneCustodyPair(DataSource d)throws SQLException{return count(d,"item_receipt")==1&&count(d,AUTH+"item_receipt")==1;}
    private static boolean untouchedOtherModes(DataSource d)throws SQLException{
        return count(d,"virtual_key_balance")==0&&count(d,"vote_key_receipt")==0&&count(d,"virtual_open_attempt")==0
            &&count(d,"slot_reservation")==0&&count(d,"slot_receipt")==0;
    }
    static void boot(DataSource app,DataSource auth,DataSource observer)throws Exception{
        var engine=new ItemCostProof(app);var q=quote();
        try(var c=observer.getConnection();var p=c.createStatement();var r=p.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")){
            ok("verified actual MariaDB 11.8.9 TLS session for isolated observer role",
                    c.getMetaData().getDatabaseProductVersion().contains("11.8.9")&&r.next()&&!r.getString(2).isBlank());
        }
        var before=parse(beforeBytes());
        ok("untouched detached paid predecessor has exact original count, slots and approved witness hash",before(before,q));
        ok("unapproved quote creation refuses without side effects",engine.reserve(q)==HOLD&&count(observer,"item_intent")==0);
        ok("least-privilege recorder cannot create its own protected approval",denies(()->approve(app,q),1142,1143));
        approve(auth,q);
        var wrong=new Quote(OWNER,ATTEMPT,LEASE,q.base(),q.others(),6);
        ok("wrong same-attempt cost count cannot reinterpret an independently protected quote",engine.reserve(wrong)==HOLD);
        ok("exact independently approved quote reserves once and then retains existing unfinished state",
             engine.reserve(q)==RESERVED_ONLY&&engine.reserve(q)==ALREADY_RESERVED_ONLY&&count(observer,"item_intent")==1);
        ok("reservation cannot mint keys, vote receipts or use another opening mode",untouchedOtherModes(observer));
        setPair(WORLD,afterBytes(q),beforeBytes());
        var obs=observed(pair(WORLD).orElseThrow(),q);
        ok("exact detached slot evidence without protected observation never creates either terminal",engine.record(obs)==HOLD&&noCustodyPair(observer));
        ok("protected observer's SQL foreign key refuses a mismatched file predecessor",
           denies(()->observe(auth,new Observed(q,obs.primary(),"f".repeat(64))),1452));
        ok("recorder cannot self-create native observation even with exact bytes",
            denies(()->observe(app,obs),1142,1143));
        observe(auth,obs);
        ok("protected observer has exactly the immutable full compressed primary and its predecessor, no paid terminal yet",
            protectedExact(observer,obs)&&noCustodyPair(observer));
        ok("read-only observer cannot forge or update paid history",
            denies(()->exec(observer,"UPDATE item_intent SET starting_count=starting_count WHERE 1=0"),1142,1143)
            &&denies(()->exec(observer,"DELETE FROM "+AUTH+"item_receipt WHERE 1=0"),1142,1143));
    }
    static void resume(DataSource app,DataSource obs,DataSource admin)throws Exception{
        var engine=new ItemCostProof(app);var q=quote();var files=pair(WORLD).orElseThrow();var seen=observed(files,q);
        ok("fresh JVM after guarded MariaDB restart sees original canonical Forge-format pair and recorded exact SQL digests",
             protectedExact(obs,seen)&&noCustodyPair(obs)&&engine.reserve(q)==ALREADY_RESERVED_ONLY);
        ok("physical predecessor cannot be reused after swapping native order or binding a different same-UUID generation",
             !binds(new Pair(files.backup(),files.primary()),q)
             &&engine.reserve(new Quote(OWNER,new UUID(100,1),LEASE,q.base(),q.others(),5))==HOLD);
        ok("a caller reusing an admitted quote with different primary bytes cannot finish",
             engine.record(new Observed(q,"a".repeat(64),q.base()))==HOLD&&noCustodyPair(obs));
        String choke=AUTH+"isolated_forge120_pair_failure";
        exec(admin,"CREATE TRIGGER "+choke+" BEFORE INSERT ON "+AUTH+
             "item_receipt FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Forge witness fixture only'");
        boolean rolled;
        try{rolled=denies(()->engine.record(seen),1644);}
        finally{exec(admin,"DROP TRIGGER "+choke);}
        ok("real failure after first SQL receipt atomically rolls back both protected lanes",rolled&&noCustodyPair(obs)&&protectedExact(obs,seen));
        ok("exact after-restart observation appends one protected pair only",engine.record(seen)==OBSERVATION_RECORDED_ONLY&&oneCustodyPair(obs));
        ok("actual duplicate SQL verification returns history only with no repeat charge, save or reward",
             engine.record(seen)==EXACT_HISTORY_ONLY&&engine.reserve(q)==EXACT_HISTORY_ONLY
             &&oneCustodyPair(obs)&&observed(pair(WORLD).orElseThrow(),q).equals(seen));
    }
    static void history(DataSource app,DataSource observer,DataSource admin)throws Exception{
        var q=quote();var engine=new ItemCostProof(app);var seen=observed(pair(WORLD).orElseThrow(),q);
        ok("new cold JVM after second real MariaDB crash sees exact protected receipt pair and stable detached native images",
            protectedExact(observer,seen)&&oneCustodyPair(observer)&&engine.record(seen)==EXACT_HISTORY_ONLY);
        ok("read-only observer can verify prior exact history, not write a new terminal",
            new ItemCostProof(observer).record(seen)==EXACT_HISTORY_ONLY
            &&denies(()->exec(observer,"DELETE FROM item_receipt WHERE 1=0"),1142,1143));
        exec(admin,"UPDATE "+AUTH+"gate_epoch SET active=0 WHERE singleton=1");
        try{
            ok("inactive operator gate holds even owner and file bytes that previously matched",
                engine.record(seen)==HOLD&&engine.reserve(q)==HOLD&&oneCustodyPair(observer));
        }finally{exec(admin,"UPDATE "+AUTH+"gate_epoch SET active=1 WHERE singleton=1");}
        ok("read-only history contains one paid quote and never touches existing virtual key or vote ledgers",
            engine.reserve(q)==EXACT_HISTORY_ONLY&&count(observer,"item_intent")==1&&untouchedOtherModes(observer)&&oneCustodyPair(observer));
    }
    public static void main(String[] arg)throws Exception{
        init();
        var recorder=db(LAB,"slot_recorder","SLOT_APP");var authority=db(AUTHORITIES,"slot_authority","SLOT_AUTH");
        var observer=db(LAB,"slot_reader","SLOT_READ");var admin=db(LAB,"slot_admin","SLOT_ADMIN");
        switch(arg[0]){
            case "boot" -> boot(recorder,authority,observer);
            case "resume" -> resume(recorder,observer,admin);
            case "history" -> history(recorder,observer,admin);
            default -> throw new IllegalArgumentException("Only isolated proof phases");
        }
    }
}
