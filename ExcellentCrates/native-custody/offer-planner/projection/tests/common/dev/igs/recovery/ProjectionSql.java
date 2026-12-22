package dev.igs.recovery;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import dev.igs.crates.preview.ConfiguredOffer;
import static dev.igs.recovery.OfferMatrix.*;
/** Test-only fixture controls; never compiled in the projection module. */
public final class ProjectionSql{
 private ProjectionSql(){}
 public static void seedCopy(Path p)throws Exception{seed(p);}
 public static ConfiguredOffer.Basis change(Path p,Reader read,boolean qty,boolean key)throws Exception{
     return replace(p,read,SOURCE.replace("diamond\",count:4","diamond\",count:"+(qty?9:4)).replace("Key: normal","Key: "+(key?"other":"normal"))).orElseThrow();
 }
 public static void setup(UUID own,ConfiguredOffer.Basis offer)throws SQLException{
    try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){identity(c,own);OfferMatrix.credit(c,own);review(c,offer);}
 }
 public static void authority(ConfiguredOffer.Basis b)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){review(c,b);}}
 public static void credit(UUID owner,int n)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){if(n==0)exec(c,"DELETE FROM virtual_key_balance WHERE player=? AND key_id='normal'",owner);else if(n==1)OfferMatrix.credit(c,owner);else throw new IllegalArgumentException();}}
 public static boolean audit(int plans,int accounts,int funds)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){
    for(var t:List.of("mixed_intent","mixed_receipt","igs_slot_authority_qa.mixed_receipt","igs_slot_authority_qa.mixed_admit","igs_slot_authority_qa.mixed_observed","virtual_open_attempt","slot_reservation","vote_key_receipt"))
        if(count(c,"SELECT COUNT(*) FROM "+t)!=0)return false;
    return count(c,"SELECT COUNT(*) FROM weighted_plan")==plans&&count(c,"SELECT COUNT(*) FROM virtual_key_balance")==accounts&&count(c,"SELECT SUM(quantity) FROM virtual_key_balance")==funds;
 }}
 public static void enabled(boolean flag)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){exec(c,"UPDATE igs_slot_authority_qa.gate_epoch SET active=? WHERE singleton=1",flag?1:0);}}
 public static void enrolled(UUID owner,boolean on)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){if(on)identity(c,owner);else exec(c,"DELETE FROM igs_slot_authority_qa.weight_identity WHERE owner=?",owner);}}
 public static boolean readOnly()throws Exception{try(var c=db("offer_reader","OFFER_READ").getConnection()){
    return sqlRefused(()->exec(c,"INSERT INTO weighted_plan SELECT * FROM weighted_plan WHERE 0"))&&sqlRefused(()->exec(c,"UPDATE virtual_key_balance SET quantity=quantity"))
     &&sqlRefused(()->exec(c,"UPDATE igs_slot_authority_qa.weight_catalog SET digest=digest"))&&sqlRefused(()->count(c,"SELECT COUNT(*) FROM vote_key_receipt"));
 }}
}
