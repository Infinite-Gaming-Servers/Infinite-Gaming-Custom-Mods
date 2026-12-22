package dev.igs.recovery;

import java.nio.file.*;import java.sql.*;import java.util.*;import java.util.concurrent.atomic.AtomicInteger;
import dev.igs.crates.preview.*;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.WeightedOpeningGameTest.checkNew;
import javax.sql.DataSource;

final class HeldBridgeCheck {
    private HeldBridgeCheck(){}
    static final OfferJournal.Identity EXPECTED=new OfferJournal.Identity("orchard","orchard_key");
    static final WeightedPolicy.Draw NONE=()->{throw new AssertionError("Unexpected redraw in held lane");};
    static final UUID OWNER=new UUID(0x4f66666572L,11),ATTEMPT=new UUID(0x4f66666572L,12);
    static Quote draft(UUID owner){return new Quote(owner,ATTEMPT,new UUID(0x4f66666572L,13),Mode.FREE_VIRTUAL,1,null,null,2,0,"a".repeat(64),"b".repeat(64),null);}
    static void review(DataSource d,String digest)throws SQLException{
        try(var c=d.getConnection();var p=c.prepareStatement("UPDATE "+AUTH+"weight_catalog SET digest=UNHEX(?) WHERE singleton=1")){
            p.setString(1,digest);if(p.executeUpdate()!=1)throw new SQLException("Fixture expected different reviewed digest");}
    }
    static int count(DataSource d,String t,UUID owner)throws SQLException{
        if(!Set.of("weighted_plan","copied_offer_terms","mixed_intent").contains(t))throw new AssertionError();
        try(var c=d.getConnection();var p=c.prepareStatement("SELECT COUNT(*) FROM "+t+" WHERE owner=?")){
            p.setBytes(1,id(owner));try(var r=p.executeQuery()){r.next();return r.getInt(1);}}
    }
    static ConfiguredOffer.QuoteBasis stage(WeightedOpeningGameTest.Fixture f,Path dir,String head,String rare)throws Exception{
        Path file=dir.resolve("crates/orchard.yml");Files.writeString(dir.resolve("keys/orchard_key.yml"),"Name: Normal Key\nVirtual: true\n");
        String two=head.replace("Key: normal, Amount: 1","Key: orchard_key, Amount: 2");
        String same=CopiedCatalogueCheck.row("gold","common",1,"emerald",2)+CopiedCatalogueCheck.row("green","common",3,"emerald",2)+rare;
        Files.writeString(file,two+same);
        HeldMenuCheck.inspect(dir,f.p,false);
        Files.writeString(file,two.replace("Key: orchard_key, Amount: 2","Key: orchard_key, Amount: 1")+same);
        return HeldMenuCheck.inspect(dir,f.p,true);
    }
    static void cases(WeightedOpeningGameTest.Fixture f,ConfiguredOffer.QuoteBasis offer,String previousReview)throws Exception{
        var q=draft(OWNER);var stock=new OfferJournal.StockBasis(q.lease(),REALM,EPOCH,q.award(),q.base(),q.other());var otherKey=new OfferJournal.Identity("orchard","normal");var otherCrate=new OfferJournal.Identity("garden","orchard_key");
        try(var c=f.admin.getConnection();var s=c.createStatement();var b=c.prepareStatement("INSERT INTO virtual_key_balance(player,key_id,quantity) VALUES(?, ?,1)");var g=c.prepareStatement("INSERT INTO "+AUTH+"weight_identity(owner,grants) VALUES(?,'-')")){
            s.executeUpdate("INSERT INTO virtual_key_catalog VALUES('orchard_key')");
            b.setBytes(1,id(OWNER));b.setString(2,"normal");b.executeUpdate();g.setBytes(1,id(OWNER));g.executeUpdate();
        }
        review(f.authority,offer.digest());
        checkNew("HO06 normal-key credit cannot fund another named key despite identical display name and accepted digest",
            f.engine.planCopied(q,EXPECTED,offer,NONE).isEmpty()&&count(f.recorder,"weighted_plan",OWNER)==0);
        try(var c=f.admin.getConnection();var b=c.prepareStatement("INSERT INTO virtual_key_balance(player,key_id,quantity) VALUES(?,'orchard_key',1)")){
            b.setBytes(1,id(OWNER));b.executeUpdate();}
        checkNew("HO07 request for another crate rejects even with a valid exact named balance",f.engine.planCopied(q,otherCrate,offer,NONE).isEmpty());
        checkNew("HO08 explicit wrong key refuses before the caller draws despite both balances now existing",f.engine.planCopied(q,otherKey,offer,NONE).isEmpty());
        boolean failed=false;
        try(var c=f.admin.getConnection();var s=c.createStatement()){
            s.execute("ALTER TABLE copied_offer_terms ADD CONSTRAINT test_pin_failure CHECK(key_id<>'orchard_key')");
            try{f.engine.planCopied(q,EXPECTED,offer,()->.8);}
            catch(SQLException ex){if(ex.getErrorCode()!=4025)throw ex;failed=true;}
            finally{s.execute("ALTER TABLE copied_offer_terms DROP CONSTRAINT test_pin_failure");}
        }
        checkNew("HO09 a rejected typed witness rolls back the already-inserted parent plan; neither survives",
            failed&&count(f.recorder,"weighted_plan",OWNER)==0&&count(f.recorder,"copied_offer_terms",OWNER)==0);
        var calls=new AtomicInteger();var held=f.engine.planCopied(q,EXPECTED,offer,()->{calls.incrementAndGet();return .99;}).orElseThrow();
        checkNew("HO10 service takes two server draws and commits a typed exact price and reward independently of menu clicks",calls.get()==2&&held.pin().name().equals("green")&&count(f.recorder,"copied_offer_terms",OWNER)==1&&count(f.recorder,"weighted_plan",OWNER)==1);
        checkNew("HO11 a legacy configured plan cannot read or reinterpret this typed price-scoped attempt",f.engine.plan(q,f.catalogA,NONE).isEmpty());
        checkNew("HO12 postcommit replay under another key cannot return the earlier plan",f.engine.planCopied(q,otherKey,null,NONE).isEmpty());
        checkNew("HO13 postcommit replay under another crate cannot return the earlier plan",f.engine.planCopied(q,otherCrate,null,NONE).isEmpty());
        checkNew("HO14 same quoted attempt ID cannot recover under another owner",f.engine.planCopied(draft(new UUID(0x4f66666572L,19)),EXPECTED,null,NONE).isEmpty());
        // Populate a normal QA admission row for the legacy binding; even that cannot admit a typed observation.
        try(var c=f.authority.getConnection();var p=c.prepareStatement("INSERT INTO "+AUTH+"mixed_admit(attempt,binding) VALUES(?,UNHEX(?))")){
            p.setBytes(1,id(ATTEMPT));p.setString(2,held.binding());p.executeUpdate();}
        checkNew("HO15 typed quote stays held even if the old test lane separately grants its legacy binding",
            f.engine.reserve(held)==Result.HOLD&&count(f.recorder,"mixed_intent",OWNER)==0);
        try(var c=f.recorder.getConnection()){
            boolean refused=false;try{OfferJournal.selectHeld(c,OWNER,ATTEMPT,EXPECTED,offer,stock);}catch(SQLException x){refused=x.getMessage().contains("caller-owned transaction");}
            checkNew("HO16 autocommit refuses selection before querying or generating a server outcome",refused);
        }
        // Exercise the actual server-owned random entry, without a menu-supplied draw or a test RNG.
        try(var c=f.recorder.getConnection();var other=f.recorder.getConnection()){
            c.setAutoCommit(false);other.setAutoCommit(false);var separate=new UUID(0x4f66666572L,21);
            var token=OfferJournal.selectHeld(c,OWNER,separate,EXPECTED,offer,stock).orElseThrow();
            checkNew("HO19 public server RNG selects an allowed option after the same reviewed price query",
                 offer.describe(token.selected().id()).filter(token.selected()::equals).isPresent());
            checkNew("HO20 held decision cannot be appended using a different MariaDB connection",
                 rejects(()->OfferJournal.append(other,separate,OWNER,"0".repeat(64),token)));
            checkNew("HO21 held decision cannot be retargeted to a different attempt inside the same transaction",
                 rejects(()->OfferJournal.append(c,ATTEMPT,OWNER,"0".repeat(64),token)));
            checkNew("HO22 held decision cannot be retargeted to a different owner inside the same transaction",
                 rejects(()->OfferJournal.append(c,separate,new UUID(1,2),"0".repeat(64),token)));
            c.rollback();other.rollback();
            checkNew("HO24 rolling back then reusing the same JDBC connection invalidates an unspent held draw",
                 stale(()->OfferJournal.append(c,separate,OWNER,"0".repeat(64),token)));
            var newToken=OfferJournal.selectHeld(c,OWNER,separate,EXPECTED,offer,stock).orElseThrow();c.commit();
            checkNew("HO25 committing then reusing the same JDBC connection cannot resurrect the prior decision",
                 stale(()->OfferJournal.append(c,separate,OWNER,"0".repeat(64),newToken)));
            c.rollback();
        }
        checkNew("HO23 inspected or discarded random decisions do not create extra plan rows or native intents",
             count(f.recorder,"weighted_plan",OWNER)==1&&count(f.recorder,"copied_offer_terms",OWNER)==1&&count(f.recorder,"mixed_intent",OWNER)==0);
        review(f.authority,previousReview);
    }
    private interface SqlCase{void run()throws SQLException;}
    private static boolean stale(SqlCase x)throws SQLException{
        try{x.run();return false;}catch(SQLException e){if(e.getErrorCode()!=1305)throw e;return true;}
    }
    private static boolean rejects(SqlCase x)throws SQLException{
        try{x.run();return false;}catch(SQLException e){if(!"Wrong or consumed held draw".equals(e.getMessage()))throw e;return true;}
    }
    static void afterRestart(WeightedOpeningGameTest.Fixture f)throws Exception{
        var held=f.engine.planCopied(draft(OWNER),EXPECTED,null,NONE).orElseThrow();
        checkNew("HO17 fresh Fabric process after DB crash recovers alternate-key held outcome with zero draws",
           held.pin().name().equals("green")&&held.item().equals("minecraft:emerald")&&held.reward()==2);
        try(var c=f.recorder.getConnection();var p=c.prepareStatement("SELECT x.key_id,x.price,x.reward,x.quantity,b.quantity FROM copied_offer_terms x JOIN virtual_key_balance b ON b.player=x.owner AND b.key_id=x.key_id WHERE x.owner=? AND x.attempt=?")){
            p.setBytes(1,id(OWNER));p.setBytes(2,id(ATTEMPT));try(var r=p.executeQuery()){
                checkNew("HO18 independent postrestart SQL confirms original key identity, price, reward and unspent matching balance",r.next()&&r.getString(1).equals("orchard_key")&&r.getInt(2)==1&&r.getString(3).equals("green")&&r.getInt(4)==2&&r.getInt(5)==1&&!r.next());}}
    }
}
