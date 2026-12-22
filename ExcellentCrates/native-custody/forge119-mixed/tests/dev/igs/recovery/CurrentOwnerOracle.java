package dev.igs.recovery;

import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.WeightedPolicy.*;

/** Inert package doesn't contain this virtual fixture driver or the writer/policy it invokes. */
public final class CurrentOwnerOracle {
    public static final long T=Instant.parse("2026-03-08T05:00:00Z").getEpochSecond();
    public static final long MORNING=Instant.parse("2026-03-09T04:00:00Z").toEpochMilli();
    private long time=T;
    private int draws;
    private final MixedCustodyProof engine=new MixedCustodyProof(Maria.verifiedTls(host(LAB),"slot_recorder",secret("REC"),secret("CA")),()->time);
    private final Catalog a,b;
    public record Shape(UUID owner,UUID attempt,UUID lease,String mode,long generation,UUID prior,UUID serial,int award,int count,String base,String others){}
    public record Planned(String pin,String binding,String scopeHash){}
    public CurrentOwnerOracle(Path one,Path two)throws java.io.IOException{a=WeightedPolicy.read(one);b=WeightedPolicy.read(two);}
    private static String secret(String env){return Objects.requireNonNull(System.getenv("F119_"+env));}
    private static String host(String db){return "localhost:"+secret("PORT")+"/"+db;}
    public static Connection admin()throws SQLException{return connection("slot_admin","DBA");}
    public static Connection witness()throws SQLException{return connection("slot_witness","READ");}
    private static Connection connection(String user,String secretName)throws SQLException{
        return Maria.verifiedTls(host(user.equals("key_issuer")?AUTHORITIES:LAB),user,secret(secretName),secret("CA")).getConnection();
    }
    public void seed(UUID owner,UUID serial)throws SQLException{
        try(var c=connection("key_issuer","ISSUER");var p=c.prepareStatement("INSERT INTO "+AUTH+"mixed_issuer VALUES(?,?,?,?,?,?,?,?,?)")){
            p.setBytes(1,id(serial));p.setBytes(2,id(owner));p.setString(3,REALM);p.setString(4,EPOCH);
            p.setInt(5,KEY_SLOT);p.setString(6,CATEGORY);p.setString(7,CARRIER);p.setString(8,FORMAT);p.setString(9,ORIGIN);one(p);
        }
        try(var c=admin();var p=c.prepareStatement("INSERT INTO virtual_key_balance(player,key_id,quantity) VALUES(?,'normal',2)")){
            p.setBytes(1,id(owner));one(p);
        }
        try(var c=connection("slot_authority","AUTH");
            var p=c.prepareStatement("INSERT INTO "+AUTH+"weight_catalog VALUES(1,UNHEX(?))");
            var q=c.prepareStatement("INSERT INTO "+AUTH+"weight_identity VALUES(?,'member')")){
            p.setString(1,a.digest());one(p);q.setBytes(1,id(owner));one(q);
        }
    }
    public String activeReview(){return a.digest();}
    public String newerReview(){return b.digest();}
    public int draws(){return draws;}
    public void clock(long offset){time=T+offset;}
    public void changeCatalog()throws SQLException{
        try(var c=connection("slot_authority","AUTH");var p=c.prepareStatement("UPDATE "+AUTH+"weight_catalog SET digest=UNHEX(?) WHERE singleton=1")){
            p.setString(1,b.digest());one(p);
        }
    }
    public boolean removedReward(String name){return b.rewards().stream().noneMatch(x->x.name().equals(name));}
    public boolean dailyHeld(Shape shape)throws SQLException{
        var x=engine.dailyStatus(quote(shape,null),"gold",a).orElseThrow();
        return x.held()&&x.dbClock()==time*1000&&x.until()==MORNING;
    }
    public boolean permanentAtCap(Shape next)throws SQLException{return engine.eligibleWindow(quote(next,null),b).isEmpty();}
    private static Quote quote(Shape s,String pin){
        return new Quote(s.owner,s.attempt,s.lease,Mode.valueOf(s.mode),s.generation,s.prior,s.serial,s.award,s.count,s.base,s.others,
            pin==null?null:Pin.parse(pin));
    }
    private static Planned portable(Quote q){return new Planned(q.pin().wire(),q.binding(),q.scopeHash());}
    public Planned plan(Shape s)throws SQLException{
        var seq=new AtomicInteger();
        return portable(engine.plan(quote(s,null),a,()->{
            int n=seq.getAndIncrement();draws++;if(n>1)throw new AssertionError("Duplicate stage draw");
            return switch(s.mode){case "FREE_VIRTUAL"->0;case "ITEM_COST"->n==0?0:0.97;case "ISSUED_KEY"->n==0?0.97:0;default->throw new AssertionError();};
        }).orElseThrow());
    }
    public Planned replay(Shape s)throws SQLException{
        return portable(engine.plan(quote(s,null),b,()->{throw new AssertionError("Reroll attempted");}).orElseThrow());
    }
    public Planned stored(UUID attempt)throws SQLException{
        try(var c=connection("slot_recorder","REC")){
            return portable(Objects.requireNonNull(MixedCustodyProof.read(c,attempt,"attempt")));
        }
    }
    public String reserve(Shape s,String pin)throws SQLException{return engine.reserve(quote(s,pin)).name();}
    public String record(Shape s,String pin,String pri,String old)throws SQLException{return engine.record(new Observation(quote(s,pin),pri,old)).name();}
    public void admit(Shape s,Planned reviewed)throws SQLException{
        try(var c=connection("slot_authority","AUTH");var p=c.prepareStatement("INSERT INTO "+PRE+" VALUES(?,UNHEX(?))")){
            p.setBytes(1,id(s.attempt));p.setString(2,reviewed.binding);one(p);
        }
    }
    public void authorize(Shape s,Planned reviewed,String pri,String old)throws SQLException{
        try(var c=connection("slot_authority","AUTH");var p=c.prepareStatement("INSERT INTO "+OBS+" VALUES(?,UNHEX(?),UNHEX(?),UNHEX(?))")){
            p.setBytes(1,id(s.attempt));p.setString(2,reviewed.binding);p.setString(3,pri);p.setString(4,old);one(p);
        }
    }
    private static void one(PreparedStatement p)throws SQLException{if(p.executeUpdate()!=1)throw new SQLException("Expected one isolated owner-fixture row");}
}
