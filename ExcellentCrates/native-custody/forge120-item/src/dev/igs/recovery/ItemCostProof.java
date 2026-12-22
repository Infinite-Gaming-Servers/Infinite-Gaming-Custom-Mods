package dev.igs.recovery;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;

/** Disposable bounded native cost custody records only; no external currency or payout interface. */
final class ItemCostProof {
    static final String MODE="ITEM_COST", COST="minecraft:iron_ingot", REWARD="minecraft:gold_ingot";
    static final int TAKE=3, GIVE=2, COST_SLOT=0, PRIZE_SLOT=2;
    static final String LAB="igs_slot_custody_qa",AUTHORITIES="igs_slot_authority_qa",AUTH=AUTHORITIES+".";
    static final String REALM="isolated-slot-realm",EPOCH="isolated-slot-epoch-01";
    private static final String INTENT="item_intent",PRE=AUTH+"item_admit",OBS=AUTH+"item_observed",GAME="item_receipt",MIRROR=AUTH+"item_receipt";
    private static final String[] TABLES={"crate_realm","crate_world_epoch","virtual_open_attempt","slot_reservation",INTENT,GAME};
    enum Result { RESERVED_ONLY, ALREADY_RESERVED_ONLY, OBSERVATION_RECORDED_ONLY, EXACT_HISTORY_ONLY, HOLD }
    record Quote(UUID owner,UUID attempt,UUID lease,String base,String others,int startingCount){
        Quote {
            if(owner==null||attempt==null||lease==null||!hash(base)||!hash(others)||startingCount<TAKE||startingCount>64)
                throw new IllegalArgumentException("Malformed single-mode native item quote");
        }
        int remainder(){return startingCount-TAKE;}
        String binding(){
            try{
                var b=new ByteArrayOutputStream();
                try(var d=new DataOutputStream(b)){
                    d.writeUTF("igs.lab.stock-custody.v1");d.writeUTF(MODE);
                    d.write(id(owner));d.write(id(attempt));d.write(id(lease));d.writeUTF(REALM);d.writeUTF(EPOCH);d.writeLong(1);
                    d.writeInt(COST_SLOT);d.writeUTF(COST);d.writeInt(TAKE);d.writeInt(startingCount);
                    d.writeInt(PRIZE_SLOT);d.writeUTF(REWARD);d.writeInt(GIVE);d.writeUTF(base);d.writeUTF(others);
                }
                return sha(b.toByteArray());
            }catch(IOException bad){throw new IllegalStateException(bad);}
        }
    }
    record Observed(Quote quote,String primary,String backup){
        Observed {
            if(quote==null||!hash(primary)||!hash(backup)||primary.equals(backup))throw new IllegalArgumentException("Invalid observed hashes");
        }
    }
    private record Receipt(String binding,String primary,String backup){}
    private enum State { NONE, EXACT, BAD }
    private final DataSource ds;
    ItemCostProof(DataSource d){ds=Objects.requireNonNull(d);}
    static String sha(byte[] b){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
        catch(java.security.NoSuchAlgorithmException bad){throw new IllegalStateException(bad);}
    }
    static byte[] id(UUID x){return ByteBuffer.allocate(16).putLong(x.getMostSignificantBits()).putLong(x.getLeastSignificantBits()).array();}
    private static UUID uuid(byte[] x){var b=ByteBuffer.wrap(x);return new UUID(b.getLong(),b.getLong());}
    private static boolean hash(String x){return x!=null&&x.matches("[a-f0-9]{64}");}
    private static String hex(byte[] x){return HexFormat.of().formatHex(x);}
    private static void put(PreparedStatement p)throws SQLException{
        if(p.executeUpdate()!=1)throw new SQLException("Expected exactly one immutable row");
    }
    private static boolean scope(Connection c)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT realm FROM crate_realm WHERE singleton=1 FOR UPDATE")){
            if(!r.next()||!REALM.equals(r.getString(1)))return false;
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT epoch FROM crate_world_epoch WHERE singleton=1 LOCK IN SHARE MODE")){
            if(!r.next()||!EPOCH.equals(r.getString(1)))return false;
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT realm,epoch,active FROM "+AUTH+"gate_epoch WHERE singleton=1 LOCK IN SHARE MODE")){
            return r.next()&&REALM.equals(r.getString(1))&&EPOCH.equals(r.getString(2))&&r.getInt(3)==1;
        }
    }
    private static boolean qualified(Connection c)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT DATABASE(),@@SESSION.foreign_key_checks,"
            +"(SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='"+AUTHORITIES+
            "' AND ENGINE='InnoDB' AND TABLE_NAME IN ('gate_epoch','item_admit','item_observed','item_receipt'))")){
            return r.next()&&LAB.equals(r.getString(1))&&r.getInt(2)==1&&r.getInt(3)==4;
        }
    }
    private static boolean admitted(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT binding FROM "+PRE+" WHERE attempt=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){return r.next()&&q.binding().equals(hex(r.getBytes(1)));}
        }
    }
    private static Quote known(Connection c,UUID key,boolean lookupOwner)throws SQLException{
        try(var p=c.prepareStatement("SELECT * FROM "+INTENT+" WHERE "+(lookupOwner?"owner=?":"attempt=?")+" LOCK IN SHARE MODE")){
            p.setBytes(1,id(key));try(var r=p.executeQuery()){
                if(!r.next())return null;
                var q=new Quote(uuid(r.getBytes("owner")),uuid(r.getBytes("attempt")),uuid(r.getBytes("lease_id")),hex(r.getBytes("base")),
                    hex(r.getBytes("others")),r.getInt("starting_count"));
                if(!q.binding().equals(hex(r.getBytes("binding")))||!REALM.equals(r.getString("realm"))||!EPOCH.equals(r.getString("epoch"))
                        ||r.getInt("generation")!=1||!COST.equals(r.getString("cost_item"))||!REWARD.equals(r.getString("reward_item"))
                        ||r.getInt("cost_quantity")!=TAKE||r.getInt("reward_quantity")!=GIVE||r.getInt("debit_slot")!=COST_SLOT
                        ||r.getInt("award_slot")!=PRIZE_SLOT)throw new SQLException("Corrupt item-custody record");
                return q;
            }
        }
    }
    private static boolean unscopedPrevious(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT 1 FROM virtual_open_attempt WHERE player=? UNION ALL SELECT 1 FROM slot_reservation WHERE owner=? LIMIT 1")){
            p.setBytes(1,id(q.owner()));p.setBytes(2,id(q.owner()));try(var r=p.executeQuery()){return r.next();}
        }
    }
    private static Receipt seen(Connection c,String lane,Quote q)throws SQLException{
        if(!Set.of(OBS,GAME,MIRROR).contains(lane))throw new IllegalArgumentException("Unrecognized custody lane");
        try(var p=c.prepareStatement("SELECT binding,primary_bytes,backup_bytes FROM "+lane+" WHERE attempt=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){
                return r.next()?new Receipt(hex(r.getBytes(1)),hex(r.getBytes(2)),hex(r.getBytes(3))):null;
            }
        }
    }
    private static State paired(Connection c,Quote q)throws SQLException{
        var a=seen(c,GAME,q);var b=seen(c,MIRROR,q);
        if(a==null&&b==null)return State.NONE;
        return a!=null&&a.equals(b)&&q.binding().equals(a.binding())&&q.base().equals(a.backup())&&!a.primary().equals(q.base())
            &&a.equals(seen(c,OBS,q))?State.EXACT:State.BAD;
    }
    private static void reserveRow(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("INSERT INTO "+INTENT+"(attempt,owner,realm,epoch,generation,debit_slot,award_slot,cost_item,"
            +"cost_quantity,starting_count,reward_item,reward_quantity,base,others,lease_id,binding) VALUES(?,?,?,?,1,?,?,?,?,?,?,?,UNHEX(?),UNHEX(?),?,UNHEX(?))")){
            p.setBytes(1,id(q.attempt()));p.setBytes(2,id(q.owner()));p.setString(3,REALM);p.setString(4,EPOCH);
            p.setInt(5,COST_SLOT);p.setInt(6,PRIZE_SLOT);p.setString(7,COST);p.setInt(8,TAKE);p.setInt(9,q.startingCount());
            p.setString(10,REWARD);p.setInt(11,GIVE);p.setString(12,q.base());p.setString(13,q.others());p.setBytes(14,id(q.lease()));
            p.setString(15,q.binding());put(p);
        }
    }
    private static void append(Connection c,String lane,Quote q,Receipt r)throws SQLException{
        if(!Set.of(GAME,MIRROR).contains(lane))throw new IllegalArgumentException("Not a receipt lane");
        try(var p=c.prepareStatement("INSERT INTO "+lane+"(attempt,binding,primary_bytes,backup_bytes) VALUES(?,UNHEX(?),UNHEX(?),UNHEX(?))")){
            p.setBytes(1,id(q.attempt()));p.setString(2,r.binding());p.setString(3,r.primary());p.setString(4,r.backup());put(p);
        }
    }
    Result reserve(Quote q)throws SQLException{
        if(q==null)return Result.HOLD;
        try(var c=Maria.open(ds,TABLES)){
            if(!qualified(c))return Result.HOLD;
            c.setAutoCommit(false);
            try{
                if(!scope(c)||unscopedPrevious(c,q)||!admitted(c,q))return Result.HOLD;
                var current=known(c,q.attempt(),false);
                if(current!=null){
                    if(!current.equals(q))return Result.HOLD;
                    return switch(paired(c,q)){
                        case NONE->Result.ALREADY_RESERVED_ONLY;
                        case EXACT->Result.EXACT_HISTORY_ONLY;
                        case BAD->Result.HOLD;
                    };
                }
                if(known(c,q.owner(),true)!=null)return Result.HOLD;
                reserveRow(c,q);c.commit();return Result.RESERVED_ONLY;
            }finally{c.rollback();}
        }
    }
    Result record(Observed o)throws SQLException{
        if(o==null)return Result.HOLD;
        try(var c=Maria.open(ds,TABLES)){
            if(!qualified(c))return Result.HOLD;
            c.setAutoCommit(false);
            try{
                var q=o.quote();
                if(!scope(c)||unscopedPrevious(c,q)||!q.equals(known(c,q.attempt(),false))||!admitted(c,q)||!q.base().equals(o.backup()))
                    return Result.HOLD;
                var expected=new Receipt(q.binding(),o.primary(),o.backup());
                if(!expected.equals(seen(c,OBS,q)))return Result.HOLD;
                var current=paired(c,q);
                if(current==State.BAD)return Result.HOLD;
                if(current==State.EXACT)return expected.equals(seen(c,GAME,q))?Result.EXACT_HISTORY_ONLY:Result.HOLD;
                append(c,GAME,q,expected);append(c,MIRROR,q,expected);
                if(paired(c,q)!=State.EXACT)throw new SQLException("Paired item custody not exact");
                c.commit();return Result.OBSERVATION_RECORDED_ONLY;
            }finally{c.rollback();}
        }
    }
}
