package dev.igs.recovery;
import java.util.*;
import java.sql.*;
import static dev.igs.recovery.OfferMatrix.*;
public final class CurrencySql{
    private CurrencySql(){}
    public static void enroll(UUID owner)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){identity(c,owner);}}
    public static void creditOnly(UUID owner)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){credit(c,owner);}}
    public static void review(String digest)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){exec(c,"INSERT INTO igs_slot_authority_qa.weight_catalog VALUES(1,UNHEX(?)) ON DUPLICATE KEY UPDATE digest=VALUES(digest)",digest);}}
    public static void epoch(boolean active)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){exec(c,"UPDATE igs_slot_authority_qa.gate_epoch SET active=? WHERE singleton=1",active?1:0);}}
    public static void rejectTerm(boolean on)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){exec(c,on?"ALTER TABLE copied_item_terms ADD CONSTRAINT reject_fixture CHECK(cost<>3)":"ALTER TABLE copied_item_terms DROP CONSTRAINT reject_fixture");}}
    public static boolean audit(int plans)throws SQLException{try(var c=db("offer_admin","OFFER_ADMIN").getConnection()){
        for(String t:List.of("mixed_intent","mixed_receipt","igs_slot_authority_qa.mixed_receipt","igs_slot_authority_qa.mixed_admit","igs_slot_authority_qa.mixed_observed","slot_reservation","virtual_open_attempt","vote_key_receipt"))if(count(c,"SELECT COUNT(*) FROM "+t)!=0)return false;
        return count(c,"SELECT COUNT(*) FROM weighted_plan")==plans&&count(c,"SELECT COUNT(*) FROM copied_item_terms")==plans&& count(c,"SELECT SUM(quantity) FROM virtual_key_balance")==1;
    }}
    public static boolean leastPrivilege()throws Exception{try(var w=db("currency_plan","CURRENCY_WRITE").getConnection();var r=db("currency_read","CURRENCY_READ").getConnection()){
     return sqlRefused(()->exec(w,"UPDATE virtual_key_balance SET quantity=quantity"))&&sqlRefused(()->exec(w,"INSERT INTO mixed_intent SELECT * FROM mixed_intent WHERE 0"))&&sqlRefused(()->exec(r,"INSERT INTO weighted_plan SELECT * FROM weighted_plan WHERE 0"))&&sqlRefused(()->count(w,"SELECT COUNT(*) FROM vote_key_receipt"));
    }}
}
