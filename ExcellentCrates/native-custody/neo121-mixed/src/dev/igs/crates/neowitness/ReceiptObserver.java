package dev.igs.crates.neowitness;

import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import net.minecraft.core.RegistryAccess;
import static dev.igs.crates.neowitness.FreeQuote.*;

/** Inert local synthetic-only read oracle for an independently written current free-slot fixture. No write statements or replay. */
final class ReceiptObserver {
    private static final String DB="igs_slot_custody_qa", AUTH="igs_slot_authority_qa";
    private static final String ACCOUNT="slot_witness";
    private static final String OBS=AUTH+".slot_observation", LOCAL=DB+".slot_receipt", PROTECTED=AUTH+".slot_receipt";
    enum State { HOLD, EXACT_PROTECTED_OBSERVATION_ONLY, EXACT_PAIRED_HISTORY_ONLY }
    record Seen(State state,ModernSavedWitness.Pair files){
        static Seen hold(){return new Seen(State.HOLD,null);}
    }
    record LocalEndpoint(String host,int port,Path ca){
        LocalEndpoint{
            if(!Set.of("localhost","127.0.0.1").contains(host)||port<1||port>65535||ca==null)
                throw new IllegalArgumentException("Local verified TLS fixture required");
        }
        Connection connect(String password)throws SQLException,IOException {
            Path p=ca.toAbsolutePath().normalize();
            if(!p.equals(p.toRealPath())||!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>32*1024)
                throw new IOException("Unverified explicit CA file");
            var options=new Properties();
            options.setProperty("user",ACCOUNT);options.setProperty("password",Objects.requireNonNull(password));
            options.setProperty("sslMode","verify-full");options.setProperty("serverSslCert",p.toString());
            options.setProperty("connectTimeout","2000");options.setProperty("socketTimeout","3000");
            return DriverManager.getConnection("jdbc:mariadb://"+host+":"+port+"/"+DB,options);
        }
    }
    private ReceiptObserver(){}
    static Seen observe(LocalEndpoint e,String secret,Path directory,FreeQuote expected,RegistryAccess registries){
        if(e==null||secret==null||expected==null)return Seen.hold();
        try{
            var files=ModernSavedWitness.read(directory,expected,registries);
            State decision;
            try(var c=e.connect(secret)){
                if(!evidenceChannel(c))return Seen.hold();
                c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
                c.setReadOnly(true);c.setAutoCommit(false);
                try(var command=c.createStatement()){command.execute("START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY");}
                try{decision=exact(c,expected,files);}finally{c.rollback();}
            }
            if(decision==State.HOLD||!files.equals(ModernSavedWitness.read(directory,expected,registries)))return Seen.hold();
            return new Seen(decision,files);
        }catch(IOException|SQLException|RuntimeException withheld){return Seen.hold();}
    }
    private static boolean evidenceChannel(Connection c)throws SQLException{
        if(!c.getAutoCommit()||!c.getMetaData().getDatabaseProductName().contains("MariaDB"))return false;
        try(var s=c.createStatement();var r=s.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")){
            if(!r.next()||r.getString(2)==null||r.getString(2).isBlank())return false;
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT DATABASE(),CURRENT_USER(),@@SESSION.foreign_key_checks,@@GLOBAL.innodb_flush_log_at_trx_commit,@@GLOBAL.require_secure_transport")){
            if(!r.next()||!DB.equals(r.getString(1))||!(ACCOUNT+"@127.0.0.1").equals(r.getString(2))||
                r.getInt(3)!=1||r.getInt(4)!=1||r.getInt(5)!=1)return false;
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT COUNT(*) FROM information_schema.TABLES WHERE ENGINE='InnoDB' "+
             "AND ((TABLE_SCHEMA='"+DB+"' AND TABLE_NAME IN ('crate_realm','crate_world_epoch','virtual_open_catalog','virtual_open_attempt','slot_reservation','slot_receipt')) "+
             "OR (TABLE_SCHEMA='"+AUTH+"' AND TABLE_NAME IN ('gate_epoch','slot_admission','slot_observation','slot_receipt')))")){
            return r.next()&&r.getInt(1)==10;
        }
    }
    private static State exact(Connection c,FreeQuote q,ModernSavedWitness.Pair p)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT a.realm,b.epoch,g.realm,g.epoch,g.active FROM crate_realm a "+
            "JOIN crate_world_epoch b ON a.singleton=b.singleton JOIN "+AUTH+".gate_epoch g ON a.singleton=g.singleton WHERE a.singleton=1")){
            if(!r.next()||!REALM.equals(r.getString(1))||!EPOCH.equals(r.getString(2))||!REALM.equals(r.getString(3))
                ||!EPOCH.equals(r.getString(4))||r.getInt(5)!=1)return State.HOLD;
        }
        try(var s=c.prepareStatement("SELECT r.owner,r.generation,r.predecessor,r.realm,r.epoch,r.slot,r.crate,r.key_id,r.item,r.amount,r.base,r.lease_id,r.binding,"+
             "o.player,o.epoch,o.crate_id,o.key_id,o.reward_item,o.reward_count,g.binding,c.key_id,c.reward_item,c.reward_count "+
             "FROM slot_reservation r JOIN virtual_open_attempt o ON r.attempt=o.attempt_id JOIN "+AUTH+".slot_admission g ON r.attempt=g.attempt "+
             "JOIN virtual_open_catalog c ON c.crate_id=r.crate WHERE r.attempt=?")){
            s.setBytes(1,id(q.attempt()));
            try(var r=s.executeQuery()){
                if(!r.next()||!Arrays.equals(id(q.owner()),r.getBytes(1))||r.getLong(2)!=1||r.getBytes(3)!=null||
                 !REALM.equals(r.getString(4))||!EPOCH.equals(r.getString(5))||r.getInt(6)!=q.slot()||!CRATE.equals(r.getString(7))
                 ||!KEY.equals(r.getString(8))||!ITEM.equals(r.getString(9))||r.getInt(10)!=COUNT||!q.base().equals(hex(r,11))
                 ||!Arrays.equals(id(q.lease()),r.getBytes(12))||!q.binding().equals(hex(r,13))
                 ||!Arrays.equals(id(q.owner()),r.getBytes(14))||!EPOCH.equals(r.getString(15))||!CRATE.equals(r.getString(16))
                 ||!KEY.equals(r.getString(17))||!ITEM.equals(r.getString(18))||r.getInt(19)!=COUNT||!q.binding().equals(hex(r,20))
                 ||!KEY.equals(r.getString(21))||!ITEM.equals(r.getString(22))||r.getInt(23)!=COUNT||r.next())return State.HOLD;
            }
        }
        var expected=new Evidence(q.binding(),p.canonical(),p.backup());
        if(!expected.equals(row(c,OBS,q)))return State.HOLD;
        var a=row(c,LOCAL,q);var b=row(c,PROTECTED,q);
        if(a==null&&b==null)return State.EXACT_PROTECTED_OBSERVATION_ONLY;
        return expected.equals(a)&&expected.equals(b)?State.EXACT_PAIRED_HISTORY_ONLY:State.HOLD;
    }
    private record Evidence(String binding,String primary,String backup){}
    private static Evidence row(Connection c,String lane,FreeQuote q)throws SQLException{
        if(!Set.of(OBS,LOCAL,PROTECTED).contains(lane))throw new IllegalArgumentException("Unsupported receipt table");
        try(var s=c.prepareStatement("SELECT binding,primary_bytes,backup_bytes FROM "+lane+" WHERE attempt=?")){
            s.setBytes(1,id(q.attempt()));
            try(var r=s.executeQuery()){
                return r.next()?new Evidence(hex(r,1),hex(r,2),hex(r,3)):null;
            }
        }
    }
    private static String hex(ResultSet r,int column)throws SQLException{
        byte[] b=r.getBytes(column);
        return b==null||b.length!=32?"":HexFormat.of().formatHex(b);
    }
}
