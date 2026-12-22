package dev.igs.recovery;

import dev.igs.crates.preview.ConfiguredOffer;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import javax.sql.DataSource;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.DoubleSupplier;
import static dev.igs.recovery.NativeOfferPlanner.*;

/** Read-only native catalogue adapter, real scoped SQL plan, no native inventory access or opening. */
public final class OfferMatrix {
    private OfferMatrix(){}
    public interface Reader{Optional<ConfiguredOffer.Basis> read(Path copy,String id)throws IOException;}
    public static final String CONFIG="Rewards:\n  Rarities:\n    alpha: {Name: Alpha, Weight: 5}\n    beta: {Name: Beta, Weight: 5}\n";
    public static final String HEAD="Name: Test Crate\nPreview: {Enabled: true, Id: default}\nOpeningCooldown: {Enabled: true, Value: 45}\nOpeningLimits: {Amount: 9}\nCostOptions:\n  fee:\n    Enabled: true\n    Name: One Key\n    Entries:\n      first: {Type: key, Key: normal, Amount: 1}\nRewards:\n  List:\n";
    public static String row(String id,String tier,String item,int count){
        return "    "+id+":\n      Type: ITEM\n      Weight: 3\n      Rarity: "+tier+"\n      ItemsData:\n        '0': {Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:\"minecraft:"+item+"\",count:"+count+"}'}}\n";
    }
    static final String GEM=row("gem","alpha","diamond",4),GOLD=row("gold","alpha","gold_ingot",2),GREEN=row("green","beta","emerald",1);
    static final String SOURCE=HEAD+GEM+GOLD+GREEN;
    private static final DoubleSupplier NONE=()->{throw new AssertionError("unexpected draw");};
    static void test(String tag,String msg,boolean pass){if(!pass)throw new AssertionError(tag+" "+msg);System.out.println("PASS "+tag+" "+msg);}
    static UUID ident(int n){return new UUID(0x4947534f46464552L,n);}
    static Request req(int n){return new Request(ident(n*10),ident(n*10+1),ident(n*10+2),2,"a".repeat(64),"b".repeat(64));}
    static byte[] id(UUID u){return MixedCustodyProof.id(u);}
    static DataSource db(String name,String env,String host,String ca){
        return Maria.verifiedTls(host+":"+System.getenv("OFFER_PORT")+"/igs_slot_custody_qa",name,System.getenv(env),System.getenv(ca));
    }
    static DataSource db(String name,String env){return db(name,env,"localhost","OFFER_CA");}
    static void exec(Connection c,String sql,Object... vals)throws SQLException{
        try(var s=c.prepareStatement(sql)){for(int i=0;i<vals.length;i++){Object v=vals[i];if(v instanceof UUID u)s.setBytes(i+1,id(u));else s.setObject(i+1,v);}s.executeUpdate();}
    }
    static long count(Connection c,String sql)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery(sql)){if(!r.next())throw new SQLException();return r.getLong(1);}
    }
    static void review(Connection c,ConfiguredOffer.Basis basis)throws SQLException{
        exec(c,"INSERT INTO igs_slot_authority_qa.weight_catalog(singleton,digest) VALUES(1,UNHEX(?)) ON DUPLICATE KEY UPDATE digest=VALUES(digest)",basis.digest());
    }
    static void identity(Connection c,UUID owner)throws SQLException{exec(c,"INSERT INTO igs_slot_authority_qa.weight_identity VALUES(?,'-')",owner);}
    static void credit(Connection c,UUID owner)throws SQLException{exec(c,"INSERT INTO virtual_key_balance VALUES(?,'normal',1)",owner);}
    @FunctionalInterface interface Throwing{void run()throws Exception;}
    static boolean sqlRefused(Throwing r)throws Exception{try{r.run();return false;}catch(SQLException expected){return true;}}
    static void seed(Path p)throws IOException{
        if(Files.exists(p))throw new IOException("temporary copy already exists");Files.createDirectory(p);
        Files.writeString(p.resolve("config.yml"),CONFIG);Files.createDirectory(p.resolve("keys"));Files.createDirectory(p.resolve("crates"));
        Files.writeString(p.resolve("keys/normal.yml"),"Name: Ordinary Key\nVirtual: true\n");
        Files.writeString(p.resolve("keys/other.yml"),"Name: Other Key\nVirtual: true\n");
        Files.writeString(p.resolve("crates/gold.yml"),SOURCE);
        Files.writeString(p.resolve("crates/silver.yml"),SOURCE);
    }
    static Optional<ConfiguredOffer.Basis> replace(Path copy,Reader r,String text)throws IOException{
        Files.writeString(copy.resolve("crates/gold.yml"),text);return r.read(copy,"gold");
    }
    public static void run(Reader read,String phase,Path scratch)throws Exception{
        Path copy=scratch.resolve("catalogue-copy");
        if(phase.equals("before"))seed(copy);
        var source=read.read(copy,"gold").orElseThrow();
        var updated=replace(copy,read,SOURCE.replace("diamond\",count:4","diamond\",count:9")).orElseThrow();
        replace(copy,read,SOURCE);
        DataSource db=db("offer_writer","OFFER_WRITE"),admin=db("offer_admin","OFFER_ADMIN");
        int port=Integer.parseInt(System.getenv("OFFER_PORT"));var bridge=NativeOfferPlanner.verifiedLocal(port,"offer_writer",System.getenv("OFFER_WRITE"),System.getenv("OFFER_CA"));var q=req(1);
        if(phase.equals("after")){
            try(var c=admin.getConnection()){
                var saved=bridge.planFirst(source,q,NONE).orElseThrow();
                test("QP15","new JVM after hard MariaDB restart returns exact earlier four-diamond plan without drawing",saved.terms().orElseThrow().quantity()==4&&saved.terms().get().offer().equals(source.digest()));
                var other=bridge.planFirst(updated,q,NONE).orElseThrow();
                test("QP16","stored held offer cannot be misrepresented as the nine-diamond revision after restart",other.status()==Status.HELD_OTHER_REVIEW&&other.terms().isEmpty());
                test("QP17","independent durable audit: three plans only, three untouched key balances, zero intents, spends or receipts",
                    count(c,"SELECT COUNT(*) FROM weighted_plan")==3&&count(c,"SELECT SUM(quantity) FROM virtual_key_balance")==3&&empty(c));
                test("QP18","independent post-restart read confirms the newer reviewed identity and unchanged copied YAML",
                    count(c,"SELECT COUNT(*) FROM igs_slot_authority_qa.weight_catalog WHERE digest=UNHEX('"+updated.digest()+"')")==1&&Files.readString(copy.resolve("crates/gold.yml")).equals(SOURCE));
            }
            return;
        }
        if(!phase.equals("before"))throw new IllegalArgumentException();
        test("OA01","real native parser projects canonical crate, one key, cap and period",source.crate().equals("gold")&&source.key().equals("normal")&&source.cap()==9&&source.period()==45);
        test("OA02","sorted projection preserves actual stack identities and both equal-weight stages",source.options().stream().map(ConfiguredOffer.Option::id).toList().equals(List.of("gem","gold","green"))
                &&source.options().stream().map(ConfiguredOffer.Option::configuredChance).toList().equals(List.of(.25,.25,.5))&&source.options().get(0).quantity()==4);
        test("OA03","reordered YAML and cosmetic crate name retain exact economic identity",replace(copy,read,(HEAD+GREEN+GOLD+GEM).replace("Test Crate","Updated crate")).orElseThrow().digest().equals(source.digest()));
        test("OA04","one changed real stack quantity changes identity without mutating prior options",!source.digest().equals(updated.digest())&&updated.options().get(0).quantity()==9&&source.options().get(0).quantity()==4);
        test("OA05","two-unit fee remains displayable but is refused for one-key planning",replace(copy,read,SOURCE.replace("Key: normal, Amount: 1","Key: normal, Amount: 2")).isEmpty());
        var paid=SOURCE.replace("Rewards:\n","  second:\n    Enabled: true\n    Name: Second option\n    Entries: {first: {Type: key, Key: other, Amount: 1}}\nRewards:\n");
        test("OA06","alternative cost is refused, not flattened into the first price",replace(copy,read,paid).isEmpty());
        test("OA07","compound key is refused, not silently reduced to one component",replace(copy,read,SOURCE.replace("Rewards:\n","      second: {Type: key, Key: other, Amount: 1}\nRewards:\n")).isEmpty());
        test("OA08","multi-stack reward cannot be silently reduced to a single paid outcome",replace(copy,read,SOURCE.replace(GEM,GEM+"        '1': {Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:\"minecraft:emerald\",count:1}'}}\n")).isEmpty());
        test("OA09","custom emerald display cannot become a payable diamond offer",replace(copy,read,SOURCE.replace("    gem:\n","    gem:\n      Custom_Preview: true\n      PreviewData: {Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:\"minecraft:emerald\",count:1}'}}\n")).isEmpty());
        test("OA10","another valid native key and another crate ID cannot enter this backend lane or inspect prior plans",bridge.planFirst(replace(copy,read,SOURCE.replace("Key: normal","Key: other")).orElseThrow(),q,NONE).isEmpty()
            &&bridge.planFirst(read.read(copy,"silver").orElseThrow(),q,NONE).isEmpty());
        replace(copy,read,SOURCE);
        System.out.println("CANONICAL "+source.digest());
        try(var c=admin.getConnection()){
            identity(c,q.owner());credit(c,q.owner());
            test("QP01","missing independent catalogue review denies before a draw or plan",bridge.planFirst(source,q,NONE).isEmpty()&&count(c,"SELECT COUNT(*) FROM weighted_plan")==0);
            review(c,source);
            var second=req(2);var third=req(3);identity(c,second.owner());
            test("QP02","unfunded virtual lane cannot produce a plan",bridge.planFirst(source,second,NONE).isEmpty());
            credit(c,second.owner());credit(c,third.owner());
            test("QP03","funded owner without independent eligibility record cannot plan",bridge.planFirst(source,third,NONE).isEmpty());
            identity(c,third.owner());
            exec(c,"UPDATE igs_slot_authority_qa.gate_epoch SET active=0 WHERE singleton=1");
            test("QP04","inactive protected epoch refuses even funded enrolled owner",bridge.planFirst(source,q,NONE).isEmpty());
            exec(c,"UPDATE igs_slot_authority_qa.gate_epoch SET active=1 WHERE singleton=1");
            var draws=new AtomicInteger();
            var plan=bridge.planFirst(source,q,()->{draws.incrementAndGet();return .5;}).orElseThrow();
            var t=plan.terms().orElseThrow();
            test("QP05","two exact boundary draws pin first sorted tier and reward using equal eligible weights",
                 draws.get()==2&&t.reward().equals("gem")&&t.rarity().equals("alpha")&&t.item().equals("minecraft:diamond")&&t.quantity()==4&&t.cap()==9&&t.period()==45&&t.chosenMillis()>0);
            test("QP06","repeating the same draft returns the same held terms without drawing",bridge.planFirst(source,q,NONE).orElseThrow().equals(plan));
            var wrongLease=new Request(q.owner(),q.attempt(),ident(85),q.awardSlot(),q.primary(),q.otherSlots());
            test("QP07","same attempt cannot be rebound to another lease",sqlRefused(()->bridge.planFirst(source,wrongLease,NONE))&&count(c,"SELECT COUNT(*) FROM weighted_plan")==1);
            test("QP08","a second attempt for one owner/generation is refused without drawing",bridge.planFirst(source,new Request(q.owner(),ident(86),ident(87),2,q.primary(),q.otherSlots()),NONE).isEmpty());
            test("QP09","request with different economics exposes no old reward as though current",bridge.planFirst(updated,q,NONE).orElseThrow().status()==Status.HELD_OTHER_REVIEW&&bridge.planFirst(updated,q,NONE).orElseThrow().terms().isEmpty());
            test("QP10","a fresh request for the new unreviewed quantity cannot plan",bridge.planFirst(updated,second,NONE).isEmpty());
            review(c,updated);
            var fresh=bridge.planFirst(updated,second,()->0d).orElseThrow().terms().orElseThrow();
            test("QP11","a newly approved revision affects only the next owner's plan",fresh.quantity()==9&&bridge.planFirst(source,q,NONE).orElseThrow().terms().orElseThrow().quantity()==4);
            var together=new CountDownLatch(1);var counter=new AtomicInteger();var pool=Executors.newFixedThreadPool(2);
            try{
                Callable<Held> call=()->{together.await(5,TimeUnit.SECONDS);return bridge.planFirst(updated,third,()->{counter.incrementAndGet();return .75;}).orElseThrow();};
                var a=pool.submit(call);var b=pool.submit(call);together.countDown();var x=a.get(15,TimeUnit.SECONDS);var y=b.get(15,TimeUnit.SECONDS);
                test("QP12","concurrent independent connections return one pinned generation and consume only one pair of draws",x.equals(y)&&counter.get()==2&&count(c,"SELECT COUNT(*) FROM weighted_plan")==3);
            }finally{pool.shutdownNow();}
            try(var writer=db.getConnection()){
                test("QP13","plan writer lacks permission to change balances, approve a revision, or insert an opening intent",
                    sqlRefused(()->exec(writer,"UPDATE virtual_key_balance SET quantity=2"))&&sqlRefused(()->exec(writer,"UPDATE igs_slot_authority_qa.weight_catalog SET digest=digest"))
                    &&sqlRefused(()->exec(writer,"INSERT INTO mixed_intent SELECT * FROM mixed_intent WHERE 0")));
            }
            test("QP14","wrong TLS trust anchor fails on a new connection, no silent fallback or ledger mutation",sqlRefused(()->NativeOfferPlanner.verifiedLocal(port,"offer_writer",System.getenv("OFFER_WRITE"),System.getenv("OFFER_WRONG_CA")).planFirst(source,q,NONE))&&empty(c));
        }
    }
    private static boolean empty(Connection c)throws SQLException{
        for(String table:List.of("mixed_intent","mixed_receipt","igs_slot_authority_qa.mixed_receipt","igs_slot_authority_qa.mixed_admit","igs_slot_authority_qa.mixed_observed","virtual_open_attempt","slot_reservation","vote_key_receipt")){
            if(count(c,"SELECT COUNT(*) FROM "+table)!=0)return false;
        }
        return true;
    }
}
