package dev.igs.crates.neowitness;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import net.minecraft.core.RegistryAccess;
import static dev.igs.crates.neowitness.FreeQuote.id;
import static dev.igs.crates.neowitness.MixedQuote.*;
import static dev.igs.crates.neowitness.ReceiptObserver.State;

/** Strict independent observation only. No new intent, redeem, terminal writer, plan selection or recovery actions. */
final class MixedReceiptObserver {
    private static final String DB="igs_slot_custody_qa", AUTH="igs_slot_authority_qa";
    private static final String PLAN="weighted_plan", INTENT="mixed_intent", GAME=DB+".mixed_receipt", MIRROR=AUTH+".mixed_receipt",
        OBS=AUTH+".mixed_observed", ADMIT=AUTH+".mixed_admit", ISSUER=AUTH+".mixed_issuer";
    record Seen(State state,ModernSavedWitness.Pair files,Long finish,Long dailyUntil){
        static Seen hold(){return new Seen(State.HOLD,null,null,null);}
    }
    private record Witness(String binding,String primary,String backup){}
    private record Terminal(Witness witness,long finish,long daily){}
    private MixedReceiptObserver(){}
    static Seen observe(ReceiptObserver.LocalEndpoint e,String secret,Path directory,MixedQuote expected,RegistryAccess registry){
        if(e==null||secret==null||expected==null)return Seen.hold();
        try {
            var files=ModernSavedWitness.readMixed(directory,expected,registry);
            Seen seen;
            try(var c=e.connect(secret)){
                if(!sameServer(c))return Seen.hold();
                c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);c.setReadOnly(true);c.setAutoCommit(false);
                try(var scope=c.createStatement()){scope.execute("START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY");}
                try{seen=inspect(c,expected,files);}finally{c.rollback();}
            }
            return seen.state()!=State.HOLD&&files.equals(ModernSavedWitness.readMixed(directory,expected,registry))?seen:Seen.hold();
        }catch(SQLException|RuntimeException|IOException bad){return Seen.hold();}
    }
    private static boolean sameServer(Connection c)throws SQLException {
        if(!c.getAutoCommit()||!c.getMetaData().getDatabaseProductName().contains("MariaDB"))return false;
        try(var s=c.createStatement();var r=s.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")){
            if(!r.next()||r.getString(2)==null||r.getString(2).isBlank())return false;
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT DATABASE(),CURRENT_USER(),@@SESSION.foreign_key_checks,@@GLOBAL.innodb_flush_log_at_trx_commit,@@GLOBAL.require_secure_transport")){
            if(!r.next()||!DB.equals(r.getString(1))||!"slot_witness@127.0.0.1".equals(r.getString(2))
                    ||r.getInt(3)!=1||r.getInt(4)!=1||r.getInt(5)!=1)return false;
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT COUNT(*) FROM information_schema.TABLES WHERE ENGINE='InnoDB' AND "
            +"((TABLE_SCHEMA='"+DB+"' AND TABLE_NAME IN ('crate_realm','crate_world_epoch','virtual_open_attempt','virtual_key_balance','slot_reservation','weighted_plan','mixed_intent','mixed_receipt')) "
            +"OR (TABLE_SCHEMA='"+AUTH+"' AND TABLE_NAME IN ('gate_epoch','mixed_admit','mixed_observed','mixed_receipt','mixed_issuer','weight_catalog','weight_identity')))")){
            return r.next()&&r.getInt(1)==15;
        }
    }
    private static boolean active(Connection c)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT a.realm,b.epoch,g.realm,g.epoch,g.active FROM crate_realm a "
            +"JOIN crate_world_epoch b USING(singleton) JOIN "+AUTH+".gate_epoch g USING(singleton) WHERE a.singleton=1")){
            return r.next()&&REALM.equals(r.getString(1))&&EPOCH.equals(r.getString(2))&&REALM.equals(r.getString(3))
                &&EPOCH.equals(r.getString(4))&&r.getInt(5)==1&&!r.next();
        }
    }
    private static boolean legacy(Connection c,UUID owner)throws SQLException {
        try(var p=c.prepareStatement("SELECT 1 FROM virtual_open_attempt WHERE player=? UNION ALL SELECT 1 FROM slot_reservation WHERE owner=? LIMIT 1")){
            p.setBytes(1,id(owner));p.setBytes(2,id(owner));try(var r=p.executeQuery()){return r.next();}
        }
    }
    private static List<MixedQuote> quotes(Connection c,UUID owner)throws SQLException{
        try(var p=c.prepareStatement("SELECT * FROM "+INTENT+" WHERE owner=? ORDER BY generation LIMIT 65")){
            p.setBytes(1,id(owner));try(var r=p.executeQuery()){
                var all=new ArrayList<MixedQuote>();
                while(r.next()){
                    var q=new MixedQuote(uuid(r,"owner"),uuid(r,"attempt"),uuid(r,"lease_id"),Mode.valueOf(r.getString("mode")),r.getLong("generation"),
                        uuid(r,"prior"),uuid(r,"serial"),r.getInt("award_slot"),r.getInt("start_count"),hex(r,"base"),hex(r,"others"),
                        MixedTiming.Pin.parse(r.getString("pin")));
                    if(!q.owner().equals(owner)||!REALM.equals(r.getString("realm"))||!EPOCH.equals(r.getString("epoch"))||q.debit()!=r.getInt("debit_slot")
                        ||!q.item().equals(r.getString("reward_item"))||q.reward()!=r.getInt("reward_quantity")||!q.pin().name().equals(r.getString("reward_name"))
                        ||!q.binding().equals(hex(r,"binding")))throw new SQLException("Inconsistent reviewed intent");
                    all.add(q);
                }
                return List.copyOf(all);
            }
        }
    }
    private static boolean allowed(Connection c,MixedQuote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT p.owner,p.generation,p.scope_hash,p.pin,p.binding,a.binding AS admitted FROM "+PLAN+" p JOIN "
            +ADMIT+" a USING(attempt) WHERE p.attempt=?")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){
                if(!r.next()||!q.owner().equals(uuid(r,"owner"))||q.generation()!=r.getLong("generation")||!q.scopeHash().equals(hex(r,"scope_hash"))
                    ||!q.pin().wire().equals(r.getString("pin"))||!q.binding().equals(hex(r,"binding"))||!q.binding().equals(hex(r,"admitted"))||r.next())return false;
            }
        }
        if(q.mode()!=Mode.ISSUED_KEY)return true;
        try(var p=c.prepareStatement("SELECT owner,realm,epoch,key_slot,category,carrier,wire_format,origin FROM "+ISSUER+" WHERE serial=?")){
            p.setBytes(1,id(q.serial()));try(var r=p.executeQuery()){
                return r.next()&&q.owner().equals(uuid(r,"owner"))&&REALM.equals(r.getString("realm"))&&EPOCH.equals(r.getString("epoch"))&&r.getInt("key_slot")==KEY_SLOT
                    &&CATEGORY.equals(r.getString("category"))&&CARRIER.equals(r.getString("carrier"))&&FORMAT.equals(r.getString("wire_format"))
                    &&ORIGIN.equals(r.getString("origin"))&&!r.next();
            }
        }
    }
    private static Terminal row(Connection c,String lane,MixedQuote q)throws SQLException{
        if(!Set.of(OBS,GAME,MIRROR).contains(lane))throw new IllegalArgumentException("Unknown lane");
        try(var p=c.prepareStatement("SELECT binding,primary_bytes,backup_bytes,"+(OBS.equals(lane)?"-1 AS finished,-1 AS daily_until":"finished,daily_until")
                  +" FROM "+lane+" WHERE attempt=?")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){
                if(!r.next())return null;
                var t=new Terminal(new Witness(hex(r,"binding"),hex(r,"primary_bytes"),hex(r,"backup_bytes")),r.getLong("finished"),r.getLong("daily_until"));
                if(r.next())throw new SQLException("Duplicate terminal");
                return t;
            }
        }
    }
    private static Seen inspect(Connection c,MixedQuote expected,ModernSavedWitness.Pair files)throws SQLException{
        if(!active(c)||legacy(c,expected.owner()))return Seen.hold();
        var chain=quotes(c,expected.owner());
        if(chain.size()!=expected.generation()||!expected.equals(chain.getLast()))return Seen.hold();
        var rewardHistory=new HashMap<String,Terminal>();var rewardClock=new HashMap<String,MixedTiming.Daily>();var used=new HashSet<UUID>();
        MixedQuote previous=null;Terminal prior=null;
        for(int j=0;j<chain.size();j++){
            var q=chain.get(j);var p=q.pin();
            if(q.generation()!=j+1L||!allowed(c,q)||q.serial()!=null&&!used.add(q.serial()))return Seen.hold();
            if(previous==null){
                if(!p.before().equals(MixedTiming.EMPTY))return Seen.hold();
            }else{
                var prev=previous.pin();
                if(!previous.attempt().equals(q.prior())||!q.base().equals(prior.witness().primary())||p.chosen()<prior.finish()
                    ||!prev.kind().equals(p.kind())||!p.before().equals(prev.kind().finish(prev.before(),prior.finish()).at(p.chosen())))return Seen.hold();
            }
            var same=rewardHistory.get(p.name());var clock=rewardClock.get(p.name());
            if(same==null?p.previousDue()!=0:!p.daily().equals(clock)||p.previousDue()!=same.daily())return Seen.hold();
            var observed=row(c,OBS,q);var a=row(c,GAME,q);var b=row(c,MIRROR,q);
            if(observed==null||!q.binding().equals(observed.witness().binding())||!q.base().equals(observed.witness().backup())
                ||q.base().equals(observed.witness().primary()))return Seen.hold();
            boolean last=j==chain.size()-1;
            if(last&&!observed.witness().equals(new Witness(q.binding(),files.canonical(),files.backup())))return Seen.hold();
            if(a==null&&b==null&&last)return new Seen(State.EXACT_PROTECTED_OBSERVATION_ONLY,files,null,null);
            if(a==null||!a.equals(b)||!a.witness().equals(observed.witness())||a.finish()<p.chosen()||a.daily()!=p.daily().next(a.finish()))return Seen.hold();
            // Same next-window arithmetic as the current owner policy; invalid historical shape is held.
            p.kind().finish(p.before(),a.finish());
            if(last)return new Seen(State.EXACT_PAIRED_HISTORY_ONLY,files,a.finish(),a.daily());
            rewardHistory.put(p.name(),a);rewardClock.put(p.name(),p.daily());previous=q;prior=a;
        }
        return Seen.hold();
    }
    private static UUID uuid(ResultSet r,String col)throws SQLException{
        byte[] raw=r.getBytes(col);if(raw==null)return null;
        if(raw.length!=16)throw new SQLException("Malformed receipt UUID");
        var b=ByteBuffer.wrap(raw);return new UUID(b.getLong(),b.getLong());
    }
    private static String hex(ResultSet r,String col)throws SQLException{
        byte[] raw=r.getBytes(col);
        if(raw==null||raw.length!=32)throw new SQLException("Malformed receipt digest");
        return HexFormat.of().formatHex(raw);
    }
}
