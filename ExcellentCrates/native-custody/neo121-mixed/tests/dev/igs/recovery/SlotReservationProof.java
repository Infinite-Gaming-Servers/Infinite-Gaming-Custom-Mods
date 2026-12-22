package dev.igs.recovery;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;

/**
 * Private MariaDB proof only: one protected free virtual hold and evidence receipt.
 * Does not grant credit, select additional rewards, mutate inventory, refund or authorize playback.
 */
public final class SlotReservationProof {
    public static final String LAB="igs_slot_custody_qa", AUTHORITIES="igs_slot_authority_qa";
    private static final String PRE=AUTHORITIES+".slot_admission",POST=AUTHORITIES+".slot_observation",
        RECORD="slot_receipt", MIRROR=AUTHORITIES+".slot_receipt";
    private static final String[] GAME_INNODB={"crate_realm","crate_world_epoch","virtual_key_catalog","virtual_key_balance","virtual_open_catalog",
            "virtual_open_attempt","slot_reservation",RECORD};
    public enum Result { RESERVED_ONLY, ALREADY_RESERVED_ONLY, EVIDENCE_RECORDED_ONLY, EXACT_HISTORY_ONLY, HOLD }
    public record Quote(UUID owner,UUID attempt,String realm,String epoch,long generation,UUID predecessor,int slot,
                        String crate,String key,String item,int count,String base,UUID lease){
        public Quote {
            if(owner==null||attempt==null||lease==null||!token(realm,64)||!token(epoch,96)||!token(crate,64)||!token(key,64)
                ||item==null||!item.matches("[a-z0-9_]{1,64}:[a-z0-9_/.-]{1,128}")||count<1||count>64||!hash(base)
                ||generation<1||(generation==1)!=(predecessor==null)||attempt.equals(predecessor)||slot<0||slot>35)
                throw new IllegalArgumentException("Malformed bounded quote");
        }
        String binding(){
            try{
                var b=new ByteArrayOutputStream();
                try(var d=new DataOutputStream(b)){
                    d.writeUTF("igs.lab.free.slot-reservation.v1");
                    d.write(id(owner));d.write(id(attempt));d.writeUTF(realm);d.writeUTF(epoch);d.writeLong(generation);
                    d.writeBoolean(predecessor!=null);if(predecessor!=null)d.write(id(predecessor));
                    d.writeInt(slot);d.writeUTF(crate);d.writeUTF(key);d.writeUTF(item);d.writeInt(count);d.writeUTF(base);d.write(id(lease));
                }
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b.toByteArray()));
            }catch(java.security.NoSuchAlgorithmException|IOException impossible){throw new IllegalStateException(impossible);}
        }
    }
    /** Untrusted proposed identifiers until independently approved and exact against one immutable HTTP-free fixture generation. */
    public record Observed(Quote quote,String canonical,String immediateBackup){
        public Observed{
            if(quote==null||!hash(canonical)||!hash(immediateBackup)||canonical.equals(immediateBackup))
                throw new IllegalArgumentException("Malformed save observation");
        }
    }
    private record Open(UUID owner,String epoch,String crate,String key,String item,int count){}
    private record Evidence(String binding,String primary,String backup){}
    private enum Pair { EMPTY, EXACT, BAD }
    private record State(Pair result,Evidence evidence){}
    private final DataSource ds;
    private final String realm,epoch;
    public SlotReservationProof(DataSource ds,String realm,String epoch) {
        this.ds=Objects.requireNonNull(ds);
        if(!token(realm,64)||!token(epoch,96))throw new IllegalArgumentException("Malformed world scope");
        this.realm=realm;this.epoch=epoch;
    }
    private static boolean token(String s,int max){return s!=null&&s.length()>=1&&s.length()<=max&&s.matches("[A-Za-z0-9][A-Za-z0-9._:-]*");}
    private static boolean hash(String s){return s!=null&&s.matches("[a-f0-9]{64}");}
    static byte[] id(UUID u){return u==null?null:ByteBuffer.allocate(16).putLong(u.getMostSignificantBits()).putLong(u.getLeastSignificantBits()).array();}
    private static UUID uuid(byte[] x){if(x==null)return null;var b=ByteBuffer.wrap(x);return new UUID(b.getLong(),b.getLong());}
    private static String hex(byte[] b){return HexFormat.of().formatHex(b);}
    private static boolean put(PreparedStatement s)throws SQLException{
        if(s.executeUpdate()!=1)throw new SQLException("Unexpected write count");return true;
    }
    private static boolean rawMatches(Open raw,Quote q){
        return raw!=null&&q.owner().equals(raw.owner())&&q.epoch().equals(raw.epoch())&&q.crate().equals(raw.crate())&&q.key().equals(raw.key())
            &&q.item().equals(raw.item())&&q.count()==raw.count();
    }
    private static Quote row(ResultSet r)throws SQLException{
        return new Quote(uuid(r.getBytes("owner")),uuid(r.getBytes("attempt")),r.getString("realm"),r.getString("epoch"),r.getLong("generation"),
            uuid(r.getBytes("predecessor")),r.getInt("slot"),r.getString("crate"),r.getString("key_id"),r.getString("item"),r.getInt("amount"),
            hex(r.getBytes("base")),uuid(r.getBytes("lease_id")));
    }
    private static Quote known(Connection c,String query,UUID u)throws SQLException{
        try(var p=c.prepareStatement(query)){
            p.setBytes(1,id(u));try(var r=p.executeQuery()){
                if(!r.next())return null;
                var q=row(r);
                if(!q.binding().equals(hex(r.getBytes("binding"))))throw new SQLException("Corrupt immutable reservation binding");
                return q;
            }
        }
    }
    private static Quote knownAttempt(Connection c,UUID a)throws SQLException{
        return known(c,"SELECT * FROM slot_reservation WHERE attempt=? LOCK IN SHARE MODE",a);
    }
    private static Quote latest(Connection c,UUID owner)throws SQLException{
        return known(c,"SELECT * FROM slot_reservation WHERE owner=? ORDER BY generation DESC LIMIT 1 LOCK IN SHARE MODE",owner);
    }
    private static Open raw(Connection c,UUID a)throws SQLException{
        try(var p=c.prepareStatement("SELECT player,epoch,crate_id,key_id,reward_item,reward_count FROM virtual_open_attempt WHERE attempt_id=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(a));try(var r=p.executeQuery()){
                return r.next()?new Open(uuid(r.getBytes(1)),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getInt(6)):null;
            }
        }
    }
    private boolean scope(Connection c,Quote q)throws SQLException{
        if(q==null||!realm.equals(q.realm())||!epoch.equals(q.epoch()))return false;
        // Same first row and order as checkpoint CrateStore grant writer; locks cover credit and attempt tally.
        try(var s=c.createStatement();var r=s.executeQuery("SELECT realm FROM crate_realm WHERE singleton=1 FOR UPDATE")){
            if(!r.next()||!realm.equals(r.getString(1)))return false;
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT epoch FROM crate_world_epoch WHERE singleton=1 LOCK IN SHARE MODE")){
            if(!r.next()||!epoch.equals(r.getString(1)))return false;
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT realm,epoch,active FROM "+AUTHORITIES+".gate_epoch WHERE singleton=1 LOCK IN SHARE MODE")){
            return r.next()&&realm.equals(r.getString(1))&&epoch.equals(r.getString(2))&&r.getInt(3)==1;
        }
    }
    private static boolean exactSchema(Connection c)throws SQLException{
        try(var q=c.createStatement();var r=q.executeQuery("SELECT DATABASE(),@@SESSION.foreign_key_checks "+
           ",(SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='"+AUTHORITIES+
           "' AND ENGINE='InnoDB' AND TABLE_NAME IN ('gate_epoch','slot_admission','slot_observation','slot_receipt'))")){
            return r.next()&&LAB.equals(r.getString(1))&&r.getInt(2)==1&&r.getInt(3)==4;
        }
    }
    private static boolean admitted(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT binding FROM "+PRE+" WHERE attempt=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){return r.next()&&q.binding().equals(hex(r.getBytes(1)));}
        }
    }
    private static boolean catalog(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT key_id,reward_item,reward_count FROM virtual_open_catalog WHERE crate_id=? LOCK IN SHARE MODE")){
            p.setString(1,q.crate());try(var r=p.executeQuery()){return r.next()&&q.key().equals(r.getString(1))&&q.item().equals(r.getString(2))&&q.count()==r.getInt(3);}
        }
    }
    private static boolean hasCredit(Connection c,Quote q)throws SQLException{
        long units;
        try(var p=c.prepareStatement("SELECT quantity FROM virtual_key_balance WHERE player=? AND key_id=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.owner()));p.setString(2,q.key());try(var r=p.executeQuery()){if(!r.next())return false;units=r.getLong(1);}
        }
        try(var p=c.prepareStatement("SELECT COUNT(*) FROM virtual_open_attempt WHERE player=? AND key_id=?")){
            p.setBytes(1,id(q.owner()));p.setString(2,q.key());try(var r=p.executeQuery()){return r.next()&&units>r.getLong(1);}
        }
    }
    private static boolean anyUnscopedPrior(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT 1 FROM virtual_open_attempt a LEFT JOIN slot_reservation r ON a.attempt_id=r.attempt "+
            "WHERE a.player=? AND r.attempt IS NULL LIMIT 1")){
            p.setBytes(1,id(q.owner()));try(var r=p.executeQuery()){return r.next();}
        }
    }
    private static Evidence evidence(Connection c,String table,UUID a)throws SQLException{
        if(!Set.of(POST,RECORD,MIRROR).contains(table))throw new IllegalArgumentException("Unknown evidence lane");
        try(var p=c.prepareStatement("SELECT binding,primary_bytes,backup_bytes FROM "+table+" WHERE attempt=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(a));try(var r=p.executeQuery()){return r.next()?new Evidence(hex(r.getBytes(1)),hex(r.getBytes(2)),hex(r.getBytes(3))):null;}
        }
    }
    private static State pair(Connection c,Quote q)throws SQLException{
        var a=evidence(c,RECORD,q.attempt());var b=evidence(c,MIRROR,q.attempt());
        if(a==null&&b==null)return new State(Pair.EMPTY,null);
        if(a==null||b==null||!a.equals(b)||!a.binding().equals(q.binding())||!a.backup().equals(q.base())
            ||a.primary().equals(q.base())||!a.equals(evidence(c,POST,q.attempt()))||!admitted(c,q)||!rawMatches(raw(c,q.attempt()),q))
            return new State(Pair.BAD,null);
        return new State(Pair.EXACT,a);
    }
    private static boolean contiguous(Connection c,Quote incoming,Quote prior)throws SQLException{
        if(prior==null)return incoming.generation()==1&&incoming.predecessor()==null;
        if(prior.generation()==Long.MAX_VALUE||incoming.generation()!=prior.generation()+1||!prior.attempt().equals(incoming.predecessor())
                ||!prior.epoch().equals(incoming.epoch())||!prior.realm().equals(incoming.realm()))return false;
        var priorTerm=pair(c,prior);
        return priorTerm.result()==Pair.EXACT&&incoming.base().equals(priorTerm.evidence().primary());
    }
    private static void insertAttempt(Connection c,Quote x)throws SQLException{
        try(var p=c.prepareStatement("INSERT INTO virtual_open_attempt(attempt_id,player,epoch,crate_id,key_id,reward_item,reward_count) VALUES(?,?,?,?,?,?,?)")){
            p.setBytes(1,id(x.attempt()));p.setBytes(2,id(x.owner()));p.setString(3,x.epoch());p.setString(4,x.crate());
            p.setString(5,x.key());p.setString(6,x.item());p.setInt(7,x.count());put(p);
        }
        try(var p=c.prepareStatement("INSERT INTO slot_reservation(attempt,owner,generation,predecessor,realm,epoch,slot,crate,key_id,item,amount,base,lease_id,binding) "+
                "VALUES(?,?,?,?,?,?,?,?,?,?,?,UNHEX(?),?,UNHEX(?))")){
            p.setBytes(1,id(x.attempt()));p.setBytes(2,id(x.owner()));p.setLong(3,x.generation());p.setBytes(4,id(x.predecessor()));p.setString(5,x.realm());
            p.setString(6,x.epoch());p.setInt(7,x.slot());p.setString(8,x.crate());p.setString(9,x.key());p.setString(10,x.item());p.setInt(11,x.count());
            p.setString(12,x.base());p.setBytes(13,id(x.lease()));p.setString(14,x.binding());put(p);
        }
    }
    private static void append(Connection c,String table,Quote q,Evidence e)throws SQLException{
        if(!Set.of(RECORD,MIRROR).contains(table))throw new IllegalArgumentException("Not a recorder lane");
        try(var p=c.prepareStatement("INSERT INTO "+table+"(attempt,binding,primary_bytes,backup_bytes) VALUES(?,UNHEX(?),UNHEX(?),UNHEX(?))")){
            p.setBytes(1,id(q.attempt()));p.setString(2,e.binding());p.setString(3,e.primary());p.setString(4,e.backup());put(p);
        }
    }
    public Result reserve(Quote x)throws SQLException{
        try(var c=Maria.open(ds,GAME_INNODB)){
            if(!exactSchema(c))return Result.HOLD;
            c.setAutoCommit(false);
            try{
                if(!scope(c,x)||!admitted(c,x))return Result.HOLD;
                var q=knownAttempt(c,x.attempt());var old=raw(c,x.attempt());
                if(old!=null||q!=null){
                    if(!x.equals(q)||!rawMatches(old,x))return Result.HOLD;
                    return switch(pair(c,x).result()){
                        case EMPTY->Result.ALREADY_RESERVED_ONLY;
                        case EXACT->Result.EXACT_HISTORY_ONLY;
                        case BAD->Result.HOLD;
                    };
                }
                if(anyUnscopedPrior(c,x)||!contiguous(c,x,latest(c,x.owner()))||!catalog(c,x)||!hasCredit(c,x))return Result.HOLD;
                insertAttempt(c,x); c.commit();
                return Result.RESERVED_ONLY;
            }finally{c.rollback();}
        }
    }
    public Result record(Observed o)throws SQLException{
        if(o==null)return Result.HOLD;
        try(var c=Maria.open(ds,GAME_INNODB)){
            if(!exactSchema(c))return Result.HOLD;
            c.setAutoCommit(false);
            try{
                var q=o.quote();
                if(!scope(c,q)||!q.equals(knownAttempt(c,q.attempt()))||!admitted(c,q)||!q.base().equals(o.immediateBackup())
                        ||!rawMatches(raw(c,q.attempt()),q))return Result.HOLD;
                var current=pair(c,q);var exact=new Evidence(q.binding(),o.canonical(),o.immediateBackup());
                var independent=evidence(c,POST,q.attempt());
                if(!exact.equals(independent))return Result.HOLD;
                if(current.result()==Pair.EXACT)return exact.equals(current.evidence())?Result.EXACT_HISTORY_ONLY:Result.HOLD;
                if(current.result()==Pair.BAD||!q.equals(latest(c,q.owner())))return Result.HOLD;
                append(c,RECORD,q,exact);append(c,MIRROR,q,exact);
                if(pair(c,q).result()!=Pair.EXACT)throw new SQLException("Coupled receipts do not agree");
                c.commit();
                return Result.EVIDENCE_RECORDED_ONLY;
            }finally{c.rollback();}
        }
    }
}
