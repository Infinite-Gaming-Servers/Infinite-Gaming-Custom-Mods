package dev.igs.crates.forgewitness;

import java.sql.*;
import java.io.IOException;

/** Read-only report on the reviewed synthetic current issuer schema; no migrated or granted key results. */
final class PhysicalAuthorityDiagnostic {
    private static final String DB="igs_slot_custody_qa", AUTH="igs_slot_authority_qa";
    enum State { UNVERIFIED_AUTHORITY, EXISTING_PROTOCOL_REJECTS_REPLACEMENT, EXISTING_PROTOCOL_BUT_WRONG_NATIVE_TARGET, NO_REVIEWED_TEMPLATE }
    private PhysicalAuthorityDiagnostic(){}
    static State inspect(ReceiptObserver.LocalEndpoint endpoint,String password,PhysicalKeyDiagnostic.Result view){
        if(endpoint==null||password==null||view==null)return State.UNVERIFIED_AUTHORITY;
        try(var c=endpoint.connect(password)){
            if(!c.getMetaData().getDatabaseProductName().contains("MariaDB"))return State.UNVERIFIED_AUTHORITY;
            try(var s=c.createStatement();var r=s.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")){
                if(!r.next()||r.getString(2)==null||r.getString(2).isBlank())return State.UNVERIFIED_AUTHORITY;
            }
            c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);c.setReadOnly(true);c.setAutoCommit(false);
            try(var s=c.createStatement()){
                s.execute("START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY");
                try{
                    try(var r=s.executeQuery("SELECT DATABASE(),CURRENT_USER(),@@SESSION.foreign_key_checks,@@GLOBAL.require_secure_transport")){
                        if(!r.next()||!DB.equals(r.getString(1))||!"slot_witness@127.0.0.1".equals(r.getString(2))
                            ||r.getInt(3)!=1||r.getInt(4)!=1)return State.UNVERIFIED_AUTHORITY;
                    }
                    try(var r=s.executeQuery("SELECT g.realm,g.epoch,g.active,e.epoch,a.realm FROM "+AUTH+".gate_epoch g "
                            +"JOIN crate_realm a USING(singleton) JOIN crate_world_epoch e USING(singleton) WHERE singleton=1")){
                        if(!r.next()||!MixedQuote.REALM.equals(r.getString(1))||!MixedQuote.EPOCH.equals(r.getString(2))||r.getInt(3)!=1
                            ||!MixedQuote.EPOCH.equals(r.getString(4))||!MixedQuote.REALM.equals(r.getString(5))||r.next())return State.UNVERIFIED_AUTHORITY;
                    }
                    if(!exactIssuerShape(s))return State.UNVERIFIED_AUTHORITY;
                    if(view.carrier()==null)return State.NO_REVIEWED_TEMPLATE;
                    return MixedQuote.CARRIER.equals(view.carrier())?State.EXISTING_PROTOCOL_BUT_WRONG_NATIVE_TARGET:State.EXISTING_PROTOCOL_REJECTS_REPLACEMENT;
                }finally{c.rollback();}
            }
        }catch(IOException|SQLException|RuntimeException bad){return State.UNVERIFIED_AUTHORITY;}
    }
    private static boolean exactIssuerShape(Statement s)throws SQLException{
        try(var r=s.executeQuery("SELECT ENGINE FROM information_schema.TABLES WHERE TABLE_SCHEMA='"+AUTH+"' AND TABLE_NAME='mixed_issuer'")){
            if(!r.next()||!"InnoDB".equals(r.getString(1))||r.next())return false;
        }
        var declared=new java.util.HashSet<String>();
        try(var r=s.executeQuery("SELECT CHECK_CLAUSE FROM information_schema.CHECK_CONSTRAINTS WHERE CONSTRAINT_SCHEMA='"+AUTH+"' AND TABLE_NAME='mixed_issuer'")){
            while(r.next())declared.add(r.getString(1).replaceAll("[`\\s()]","").replace("_binary",""));
        }
        return declared.equals(java.util.Set.of("key_slot=3","carrier='minecraft:trial_key'","category='fixture-issued-gold'",
            "wire_format='igs.fixture.issued.v1'","origin='PRIVATE_FIXTURE_SERVER'"));
    }
}
