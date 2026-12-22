package dev.igs.recovery;

import com.mojang.authlib.GameProfile;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import static dev.igs.recovery.WeightedPolicy.*;
import javax.sql.DataSource;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.MixedCustodyProof.Result.*;

public final class WeightedOpeningGameTest implements FabricGameTest {
    static final UUID OWNER=SyntheticOwner.OWNER,SERIAL=new UUID(0x4d69786564L,41);
    static final UUID A1=new UUID(0x4d69786564L,1), A2=new UUID(0x4d69786564L,2), A3=new UUID(0x4d69786564L,3);
    private static final AtomicInteger APPLICATIONS=new AtomicInteger(), RELEASED=new AtomicInteger(), DRAWS=new AtomicInteger();
    
    private static final long T=Instant.parse("2026-03-08T05:00:00Z").getEpochSecond();
    private static final long MORNING=Instant.parse("2026-03-09T04:00:00Z").toEpochMilli();
    private static final Daily EAST=new Daily("America/New_York");
    private static final Draw WHEN_HELD=()->{throw new AssertionError("Reroll while held or replaying a frozen quote");};
    private static final String MARKER="igs_slot_mixed_receipt";
    private static DataSource db(String schema,String user,String env){
        return Maria.verifiedTls("localhost:"+System.getenv("SLOT_PORT")+"/"+schema,user,System.getenv(env),System.getenv("SLOT_CA"));
    }
    public static void checkNew(String title,boolean ok){ck(title,ok);}
    static void ck(String title,boolean ok){if(!ok)throw new AssertionError(title);System.out.println("PASS N "+title);}
    interface Step<T>{T run()throws Exception;}
    interface Then<T>{void done(T value)throws Exception;}
    private static <T> CompletableFuture<T> sql(Executor thread,MinecraftServer s,Step<T> work){
        return CompletableFuture.supplyAsync(()->{
            try{if(s.method_18854())throw new IllegalStateException("JDBC attempted on native tick");return work.run();}
            catch(Exception e){throw new CompletionException(e);}
        },thread);
    }
    private static <T> void await(class_4516 g,CompletableFuture<T> running,Then<T> done){
        try{
            if(!running.isDone()){g.method_36003(1,()->await(g,running,done));return;}
            done.done(running.join());
        }catch(Exception e){throw new AssertionError(e);}
    }
    private static boolean noOpening(MinecraftServer server){
        var d=server.method_3734().method_9235().getRoot();
        var r=d.getChild("igscrates");var b=r==null?null:r.getChild("browse");
        boolean enabled = "enabled".equals(System.getenv("IGS_CRATES_PLAY"));
        var play = r == null ? null : r.getChild("play");
        return r!=null&&r.getChildren().size()==(enabled?2:1)&&b!=null
            && (enabled ? play!=null && play.getChildren().stream().map(n -> n.getName())
                .collect(java.util.stream.Collectors.toSet()).equals(Set.of("inbox","open","physical","withdraw","claim")) : play==null)
            &&b.getChildren().stream().map(com.mojang.brigadier.tree.CommandNode::getName).collect(java.util.stream.Collectors.toSet())
                .equals(Set.of("list","preview","milestones","status","validate","reload","keys"))&&d.getChild("crates")==null;
    }
    private static class_3222 actor(MinecraftServer s,class_3218 w){
        return new class_3222(s,w,new GameProfile(OWNER,"MixedCustodyProof"),class_8791.method_53821());
    }
    private static int count(class_3222 p,int slot){return p.method_31548().method_5438(slot).method_7947();}
    private static NativeMixedWitness.Image memory(MinecraftServer s,class_3222 p)throws Exception{
        var out=new ByteArrayOutputStream();class_2507.method_10634(p.method_5647(new class_2487()),out);
        return NativeMixedWitness.parse(s,out.toByteArray());
    }
    private static Quote quote(Mode mode,UUID attempt,long seq,Quote prior,int award,NativeMixedWitness.Image base){
        int n=switch(mode){
            case FREE_VIRTUAL->0;
            case ITEM_COST->base.inventory().get(ITEM_SLOT).method_10550("count");
            case ISSUED_KEY->1;
        };
        return new Quote(OWNER,attempt,new UUID(0x4c65617365L,attempt.getLeastSignificantBits()),mode,seq,prior==null?null:prior.attempt(),
            mode==Mode.ISSUED_KEY?SERIAL:null,award,n,base.hash(),NativeMixedWitness.others(base,mode,award),null);
    }
    static void seed(DataSource issuer,DataSource admin)throws SQLException {
        try(var c=issuer.getConnection();var a=c.prepareStatement("INSERT INTO "+AUTH+"mixed_issuer(serial,owner,realm,epoch,key_slot,"
            +"category,carrier,wire_format,origin) VALUES(?,?,?,?,?,?,?,?,?)")){
            a.setBytes(1,id(SERIAL));a.setBytes(2,id(OWNER));a.setString(3,REALM);a.setString(4,EPOCH);a.setInt(5,KEY_SLOT);
            a.setString(6,CATEGORY);a.setString(7,CARRIER);a.setString(8,FORMAT);a.setString(9,ORIGIN);
            if(a.executeUpdate()!=1)throw new SQLException("Separate scoped mixed serial missing");
        }
        try(var c=admin.getConnection();var a=c.prepareStatement("INSERT INTO virtual_key_balance(player,key_id,quantity) VALUES(?,'normal',2)")){
            a.setBytes(1,id(OWNER));if(a.executeUpdate()!=1)throw new SQLException("Independent fixture credit missing");
        }
    }
    private static void admit(DataSource authority,Quote q)throws SQLException{
        try(var c=authority.getConnection();var read=c.prepareStatement("SELECT LOWER(HEX(binding)) FROM "+PRE+" WHERE attempt=?");
                                        var a=c.prepareStatement("INSERT INTO "+PRE+"(attempt,binding) VALUES(?,UNHEX(?))")){
            read.setBytes(1,id(q.attempt()));try(var r=read.executeQuery()){
                if(r.next()){if(!q.binding().equals(r.getString(1)))throw new SQLException("Nonmatching retained admissions");return;}
            }
            a.setBytes(1,id(q.attempt()));a.setString(2,q.binding());if(a.executeUpdate()!=1)throw new SQLException("Missing protected mixed admission");
        }
    }
    private static void observe(DataSource authority,Observation o)throws SQLException{
        try(var c=authority.getConnection();var a=c.prepareStatement("INSERT INTO "+OBS+"(attempt,binding,primary_bytes,backup_bytes) VALUES(?,UNHEX(?),UNHEX(?),UNHEX(?))")){
            a.setBytes(1,id(o.quote().attempt()));a.setString(2,o.quote().binding());a.setString(3,o.primary());a.setString(4,o.backup());
            if(a.executeUpdate()!=1)throw new SQLException("Missing protected mixed observation");
        }
    }
    private static Observation observed(DataSource d,UUID attempt)throws SQLException{
        try(var c=d.getConnection();var q=c.prepareStatement("SELECT LOWER(HEX(binding)),LOWER(HEX(primary_bytes)),LOWER(HEX(backup_bytes)) FROM "+OBS+" WHERE attempt=?")){
            q.setBytes(1,id(attempt));var known=MixedCustodyProof.read(c,attempt,"attempt");
            try(var r=q.executeQuery()){
                if(known==null||!r.next()||!known.binding().equals(r.getString(1)))throw new SQLException("Spliced or absent observed mixed proof");
                return new Observation(known,r.getString(2),r.getString(3));
            }
        }
    }
    private static int scalar(DataSource d,String query)throws SQLException{
        try(var c=d.getConnection();var s=c.createStatement();var r=s.executeQuery(query)){
            if(!r.next())throw new SQLException("Missing exact SQL scalar");return r.getInt(1);
        }
    }
    private static void exec(DataSource d,String sql)throws SQLException{
        try(var c=d.getConnection();var s=c.createStatement()){s.executeUpdate(sql);}
    }
    private static boolean marked(class_3222 p,Quote q){
        var item=p.method_31548().method_5438(q.award());
        var c=item.method_57824(class_9334.field_49628);
        return count(p,q.award())==q.reward()&&q.item().equals(class_7923.field_41178.method_10221(item.method_7909()).toString())
            &&c!=null&&NativeMixedWitness.mark(q).equals(c.method_57461().method_10562(MARKER));
    }
    private static void review(DataSource authority,Catalog c,boolean initial)throws SQLException{
        try(var x=authority.getConnection()){
            if(initial){
                try(var p=x.prepareStatement("INSERT INTO "+AUTH+"weight_identity(owner,grants) VALUES(?,'member')")){
                    p.setBytes(1,id(OWNER));if(p.executeUpdate()!=1)throw new SQLException("No protected permission review");
                }
            }
            try(var p=x.prepareStatement(initial?"INSERT INTO "+AUTH+"weight_catalog(singleton,digest) VALUES(1,UNHEX(?))":
                "UPDATE "+AUTH+"weight_catalog SET digest=UNHEX(?) WHERE singleton=1")){
                p.setString(1,c.digest());if(p.executeUpdate()!=1)throw new SQLException("No protected catalog review");
            }
        }
    }
    private static long finished(DataSource recorder,Quote q)throws SQLException{
        try(var c=recorder.getConnection();var p=c.prepareStatement("SELECT finished FROM "+GAME+" WHERE attempt=?")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){if(!r.next())throw new SQLException("Missing finish");return r.getLong(1);}
        }
    }
    private static Draw draw(Mode mode){
        var idx=new AtomicInteger();
        return ()->{
            int i=idx.getAndIncrement();DRAWS.incrementAndGet();
            if(i>1)throw new AssertionError("One rarity and one reward draw only");
            return switch(mode){case FREE_VIRTUAL->0;case ITEM_COST->i==0?0:0.25;case ISSUED_KEY->i==0?0.97:0.75;};
        };
    }

    private static Map<String,Long> cleanDaily(Catalog c){
        var by=new HashMap<String,Long>();for(var r:c.rewards())by.put(r.name(),0L);return Map.copyOf(by);
    }
    private static Pin literal(Catalog c,double first,double second){
        var i=new AtomicInteger();
        return pick(c,Set.of("member"),EMPTY,T*1000,cleanDaily(c),()->i.getAndIncrement()==0?first:second).orElseThrow();
    }
    private static void selectorChecks(Catalog tie)throws IOException{
        var control=Path.of(System.getenv("IGS_CATALOG_A")).resolveSibling("control-unequal.weights");
        var c=WeightedPolicy.read(control);
        ck("two-stage rarity boundary draws ordinary at the upstream ascending weight subtraction equality",literal(c,2.0/7.0,0.99).name().equals("gold"));
        ck("distinct rarity is weighted once regardless eligible reward count",literal(c,0.20,0.0).tier().equals("ordinary")&&literal(c,0.30,0.0).tier().equals("rare"));
        ck("within selected rarity the exact second boundary returns gem at equality",literal(c,0.99,2.0/7.0).name().equals("gem"));
        ck("within selected rarity a larger second draw selects emerald, not an out-of-tier reward",literal(c,0.99,0.29).name().equals("emerald"));
        ck("required-any allows an eligible member and ignored-any excludes their differently marked reward",
            c.rewards().stream().filter(x->x.name().equals("gem")).findFirst().orElseThrow().eligible(Set.of("member"))
            &&!c.rewards().stream().filter(x->x.name().equals("ignored_member")).findFirst().orElseThrow().eligible(Set.of("member"))
            &&!c.rewards().stream().filter(x->x.name().equals("staff_only")).findFirst().orElseThrow().eligible(Set.of("member")));
        ck("zero-weight content stays unrollable in otherwise eligible rarity",
            c.rewards().stream().filter(x->x.name().equals("unrollable")).noneMatch(x->x.eligible(Set.of("member"))));
        var fixed=new Fixed(3,60);
        ck("pinned upstream completion after previously active expiry resets streak after increment and starts a new window",
            fixed.finish(new Window((T+10)*1000,2),(T+11)*1000).equals(new Window((T+71)*1000,0)));
        ck("at an exact fixed deadline the old streak remains active, one later instant resets",
            new Window((T+10)*1000,3).at((T+10)*1000).streak()==3&&new Window((T+10)*1000,3).at((T+10)*1000+1).equals(EMPTY));
        String raw=Files.readString(control);

        ck("negative opening duration normalizes to the exact persistent sentinel and never abandons its streak",
            c.fixed().seconds()==-1&&c.fixed().finish(EMPTY,(T+5)*1000).equals(new Window(-1,1))
            &&c.fixed().finish(new Window(-1,2),(T+100000)*1000).at(Long.MAX_VALUE).equals(new Window(-1,3)));
        ck("configured spring DST midnight uses a 23-hour day rather than adding 24 hours",
            EAST.next((T+5)*1000)==MORNING&&MORNING-T*1000==23L*3600*1000);
        long fall=Instant.parse("2026-11-01T04:00:00Z").toEpochMilli();
        ck("configured fall DST midnight uses a 25-hour day rather than adding 24 hours",
            EAST.next(fall+5)==Instant.parse("2026-11-02T05:00:00Z").toEpochMilli()&&EAST.next(fall+5)-fall==25L*3600*1000);
        ck("reward DAILY is still held at exact zoned midnight and becomes eligible strictly after",
            EAST.held(MORNING,MORNING)&&!EAST.held(MORNING,MORNING+1));
        ck("unsupported crate-level DAILY, invalid configured zone, foreign item types, and nonpositive rarity are refused",
            refuses(()->parse(raw.replace("PERMANENT","DAILY").getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
            &&refuses(()->parse(raw.replace("America/New_York","Mars/Unknown").getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
            &&refuses(()->parse(raw.replace("PLAIN_ITEM","COMMAND").getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
            &&refuses(()->parse(raw.replace("rare|5","rare|0").getBytes(java.nio.charset.StandardCharsets.US_ASCII))));
        ck("EW01 equal tier weight: lower half is ordinary",literal(tie,.25,.7).tier().equals("ordinary"));
        ck("EW02 exact tier boundary keeps upstream inclusive bucket",literal(tie,.5,.3).tier().equals("ordinary"));
        ck("EW03 first representable value beyond tier boundary enters rare",literal(tie,Math.nextUp(.5),.3).tier().equals("rare"));
        ck("EW04 equal rewards: inclusive boundary selects canonical emerald",literal(tie,.75,.5).name().equals("emerald"));
        ck("EW05 next representable reward draw selects gem",literal(tie,.75,Math.nextUp(.5)).name().equals("gem"));
        var masses=new HashMap<String,Integer>(); for(int i=0;i<16;i++)for(int j=0;j<16;j++)
            masses.merge(literal(tie,(i+.5)/16.,(j+.5)/16.).name(),1,Integer::sum);
        ck("EW06 equal tiers are not multiplied by tier size: gold 128, emerald 64, gem 64",
            masses.equals(Map.of("gold",128,"emerald",64,"gem",64)));
        var rev=new ArrayList<>(tie.rewards());Collections.reverse(rev);var reordered=new Catalog(tie.digest(),tie.fixed(),tie.tiers(),rev);
        ck("EW07 reversed declaration order preserves selected identities across all four buckets",
            java.util.stream.Stream.of(.25,.75).allMatch(i->java.util.stream.Stream.of(.25,.75).allMatch(j->literal(reordered,i,j).equals(literal(tie,i,j)))));
        var held=new HashMap<>(cleanDaily(tie));held.put("gold",MORNING);
        var n=new AtomicInteger();
        var sub=pick(tie,Set.of("member"),EMPTY,T*1000,held,()->{n.incrementAndGet();return .75;}).orElseThrow();
        ck("EW08 cooldown removes empty tier before lottery; exactly two draws",sub.name().equals("gem")&&n.get()==2);
        ck("EW09 permanent opening cap still returns no prize and consumes zero draws",pick(tie,Set.of("member"),new Window(-1,3),T*1000,cleanDaily(tie),WHEN_HELD).isEmpty());
        ck("EW10 persisted equal-weight pin has exact canonical parse round trip",Pin.parse(sub.wire()).equals(sub));
        ck("EW11 upper endpoint at one and non-finite draws still refused",refuses(()->literal(tie,1,.25))&&refuses(()->literal(tie,.75,Double.NaN)));
        ck("EW12 zero endpoint selects first eligible positive tier without zero-weight prize",literal(tie,0,0).name().equals("gold"));

        var positives=tie.rewards().stream().filter(v->v.eligible(Set.of("member"))).toList();
        var baseWeights=new HashMap<String,Double>();tie.tiers().forEach((k,t)->baseWeights.put(k,t.weight()));
        var display=dev.igs.crates.policy.RewardBuckets.configured(positives,Reward::name,Reward::tier,Reward::weight,baseWeights);
        ck("EW13 packaged native preview uses precisely the same conditional mass as sealed draws",
            java.util.stream.IntStream.range(0,positives.size()).allMatch(i->display.get(i)==masses.get(positives.get(i).name())/256.0));
        ck("EW14 missing eligible rarity rejected rather than rendered as zero percent",refuses(()->dev.igs.crates.policy.RewardBuckets.configured(
            positives,Reward::name,Reward::tier,Reward::weight,Map.of())));
        var k=new ArrayList<>(positives);k.add(positives.get(0));
        ck("EW15 duplicate displayed prize ID does not aggregate silently",refuses(()->dev.igs.crates.policy.RewardBuckets.configured(k,
            Reward::name,Reward::tier,Reward::weight,baseWeights)));
        var actionFile=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("igs_crates").orElseThrow().getOrigin().getPaths();
        ck("EW16 runtime odds class comes from sole packaged server mod, not fixture or external classpath",
            actionFile.size()==1&&Path.of(dev.igs.crates.policy.RewardBuckets.class.getProtectionDomain().getCodeSource().getLocation().getPath()).toRealPath().equals(actionFile.get(0).toRealPath()));

    }
    private static boolean refuses(Runnable task){
        try{task.run();return false;}catch(IllegalArgumentException expected){return true;}
    }
    private static UUID probe(long n){return new UUID(0x50726f6265L,n);}
    record History(Observation one,Observation two,Observation three){}
    final class Fixture{
        final class_4516 gt; final MinecraftServer s;final class_3218 w;final class_3222 p;
        final ExecutorService thread;
        final DataSource admin,issuer,authority,recorder;
        final MixedCustodyProof engine;
        final AtomicLong sqlSeconds=new AtomicLong(T);
        final Catalog catalogA,catalogB,otherZone;
        Fixture(class_4516 g)throws IOException{
            gt=g;w=g.method_35943();s=w.method_8503();p=actor(s,w);
            thread=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"mixed-fixture-sql");t.setDaemon(true);return t;});
            recorder=db(LAB,"slot_recorder","SLOT_APP");admin=db(LAB,"slot_admin","SLOT_ADMIN");
            issuer=db(AUTHORITIES,"key_issuer","SLOT_ISSUER");authority=db(AUTHORITIES,"slot_authority","SLOT_AUTH");
            engine=new MixedCustodyProof(recorder,sqlSeconds::get);
            catalogA=WeightedPolicy.read(Path.of(System.getenv("IGS_CATALOG_A")));
            catalogB=WeightedPolicy.read(Path.of(System.getenv("IGS_CATALOG_B")));
            otherZone=parse(Files.readString(Path.of(System.getenv("IGS_CATALOG_B"))).replace("America/New_York","America/Los_Angeles")
                .getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        }
        <T> void onDb(Step<T> work,Then<T> back){await(gt,sql(thread,s,work),back);}
        void boot()throws Exception{
            selectorChecks(catalogA);
            ck("new disposable world starts without prior canonical player save",Files.notExists(NativeMixedWitness.primary(s),LinkOption.NOFOLLOW_LINKS));
            onDb(()->{
                seed(issuer,admin);review(authority,catalogA,true);
                return scalar(recorder,"SELECT COUNT(*) FROM "+AUTH+"mixed_issuer")==1
                    &&scalar(recorder,"SELECT COUNT(*) FROM weighted_plan")==0&&DRAWS.get()==0
                    &&scalar(recorder,"SELECT SUM(quantity) FROM virtual_key_balance")==2;
            },ok->{
                ck("independent fixture funding and scoped native issuance precede all three modes without V2",ok);
                p.method_31548().method_5447(ITEM_SLOT,new class_1799(class_1802.field_8620,8));
                p.method_31548().method_5447(5,new class_1799(class_1802.field_8118,1));
                p.method_31548().method_5447(KEY_SLOT,NativeMixedWitness.nativeKey(OWNER,SERIAL));
                ck("exact owner native baseline reaches stock save once",SyntheticOwner.baseline(s,p));
                var start=NativeMixedWitness.baseline(s,true);
                step(quote(Mode.FREE_VIRTUAL,A1,1,null,2,start));
            });
        }
        void step(Quote draft)throws Exception{
            var original=NativeMixedWitness.baseline(s,false);
            ck(draft.mode()+" canonical stock predecessor remains exact before reviewed selection",
                NativeMixedWitness.before(original,draft)&&NativeMixedWitness.before(memory(s,p),draft));
            sqlSeconds.set(T+switch(draft.mode()){case FREE_VIRTUAL->1;case ITEM_COST->10;case ISSUED_KEY->20;});

            onDb(()->{
                if(draft.mode()==Mode.ITEM_COST){
                    var held=engine.dailyStatus(draft,"gold",catalogA).orElseThrow();
                    if(!held.held()||held.dbClock()!=(T+10)*1000||held.until()!=MORNING)
                        throw new IllegalStateException("Existing reviewed daily prize was not held on the actual role database clock");
                }
                return engine.plan(draft,catalogA,draw(draft.mode())).orElseThrow();
            },q->perform(q,original));
        }
        void perform(Quote q,NativeMixedWitness.Image original)throws Exception{
            var pin=q.pin();
            long offset=switch(q.mode()){case FREE_VIRTUAL->1;case ITEM_COST->10;case ISSUED_KEY->20;};
            String item=switch(q.mode()){case FREE_VIRTUAL->"minecraft:gold_ingot";case ITEM_COST->"minecraft:emerald";case ISSUED_KEY->"minecraft:diamond";};
            var expectedWindow=q.generation()==1?EMPTY:new Window(-1,(int)q.generation()-1);
            ck(q.mode()+" unique exact SQL-time rarity/reward draw pinned before native freeze",
                q.item().equals(item)&&q.pin().chosen()==(T+offset)*1000&&pin.before().equals(expectedWindow)
                
                &&q.pin().kind().seconds()==-1&&(q.mode()==Mode.FREE_VIRTUAL?q.pin().daily().equals(EAST):!q.pin().daily().active())
                &&q.pin().previousDue()==0&&DRAWS.get()==2*q.generation());
            if(q.mode()==Mode.ITEM_COST){
                ck("earlier DAILY gold is excluded by actual scoped SQL before rarity draw, leaving exact rare emerald",
                    q.item().equals("minecraft:emerald")&&q.pin().tier().equals("rare"));
            }
            if(!NativeMixedWitness.before(memory(s,p),q)||!NativeMixedWitness.before(NativeMixedWitness.baseline(s,false),q))throw new AssertionError("basis drift during selection");
            var freeze=MixedFreeze.hold(s,p,q,false);
            p.method_31548().method_5447(5,new class_1799(class_1802.field_8118,4));
            ck(q.mode()+" unpermitted stock setter held while reviewed quote awaits protected admission",MixedFreeze.active(freeze)&&count(p,5)==1);
            onDb(()->{
                if(engine.reserve(q)!=HOLD)return false;
                admit(authority,q);
                if(engine.reserve(q)!=RESERVED_ONLY||engine.reserve(q)!=ALREADY_RESERVED_ONLY)return false;
                if(q.mode()==Mode.ISSUED_KEY){
                    review(authority,catalogB,false);
                    return catalogB.rewards().stream().noneMatch(r->r.name().equals(q.pin().name()))
                        &&engine.plan(q.with(null),catalogB,WHEN_HELD).filter(q::equals).isPresent();
                }
                return true;
            },okay->{
                ck(q.mode()+" reviewed immutable quote reserved once, cannot reroll under active catalog edits",okay);
                var stale=actor(s,w);stale.method_31548().method_5447(ITEM_SLOT,new class_1799(class_1802.field_8620,14));
                SyntheticOwner.attemptedStale(s,stale);
                if(!okay||!MixedFreeze.active(freeze)||!NativeMixedWitness.before(memory(s,p),q)||!NativeMixedWitness.before(NativeMixedWitness.baseline(s,false),q))
                    throw new AssertionError("native basis changed while SQL was running");
                ck(q.mode()+" single authorized native stage allows no duplicate mutation",MixedFreeze.stage(freeze)&&!MixedFreeze.stage(freeze));
                APPLICATIONS.incrementAndGet();
                var predicted=memory(s,p);
                ck(q.mode()+" entire forecast patches only exact selected slots with prior rewards/other stacks retained",
                    NativeMixedWitness.binds(new NativeMixedWitness.Pair(predicted,original),q));
                ck(q.mode()+" actual guarded stock write can be invoked once, not repeated",SyntheticOwner.mutation(freeze)&&!SyntheticOwner.mutation(freeze));
                var pair=NativeMixedWitness.paired(s,true);var proof=NativeMixedWitness.exact(pair,q);
                ck(q.mode()+" native primary and immediate backup exact under retained fixture ownership",
                    proof.primary().equals(predicted.hash())&&proof.backup().equals(original.hash())&&MixedFreeze.active(freeze));
                ck(q.mode()+" early requested release cannot open an unpaired frozen generation",!MixedFreeze.release(freeze,proof,HOLD)&&MixedFreeze.active(freeze));
                if(q.mode()==Mode.ISSUED_KEY){
                    onDb(()->{
                        if(engine.record(proof)!=HOLD||engine.plan(q.with(null),catalogB,WHEN_HELD).filter(q::equals).isEmpty())return false;
                        observe(authority,proof);
                        return scalar(recorder,"SELECT COUNT(*) FROM "+INTENT)==3&&scalar(recorder,"SELECT COUNT(*) FROM "+GAME)==2
                            &&scalar(recorder,"SELECT COUNT(*) FROM "+MIRROR)==2&&proof.equals(observed(recorder,q.attempt()));
                    },waiting->{
                        ck("true native third-mode save and protected observation are durable while shared receipt remains pending",
                            waiting&&APPLICATIONS.get()==3&&RELEASED.get()==2&&MixedFreeze.active(freeze));
                        System.out.println("QA REAL MIXED FABRIC HALT AFTER THREE STOCK SAVES WITH THIRD RECEIPT PENDING");
                        System.out.flush();Runtime.getRuntime().halt(83);
                    });
                    return;
                }
                Mode nextMode=q.mode()==Mode.FREE_VIRTUAL?Mode.ITEM_COST:Mode.ISSUED_KEY;
                Quote next=quote(nextMode,q.generation()==1?A2:A3,q.generation()+1,q,q.generation()==1?6:7,pair.primary());
                Quote alternate=quote(q.generation()==1?Mode.ISSUED_KEY:Mode.FREE_VIRTUAL,probe(30+q.generation()),q.generation()+1,q,8,pair.primary());
                ck(q.mode()+" two eligible native successor shapes exist before prior receipt and have exact same protected base",
                    NativeMixedWitness.before(pair.primary(),next)&&NativeMixedWitness.before(pair.primary(),alternate));
                onDb(()->{
                    if(engine.record(proof)!=HOLD)return Result.HOLD;
                    observe(authority,proof);
                    if(engine.plan(next,catalogA,WHEN_HELD).isPresent()||engine.plan(alternate,catalogA,WHEN_HELD).isPresent()
                        ||scalar(recorder,"SELECT COUNT(*) FROM "+INTENT)!=q.generation())return Result.HOLD;
                    sqlSeconds.set(T+(q.mode()==Mode.FREE_VIRTUAL?5:15));
                    var done=engine.record(proof);
                    if(finished(recorder,q)!=sqlSeconds.get()*1000)return Result.HOLD;
                    return done;
                },kind->{
                    ck(q.mode()+" held SQL predecessor blocked both eligible cross-mode successors before any further draw before actual paired receipt",kind==RECORDED_ONLY);
                    ck(q.mode()+" exact paired native proof releases local freeze before the next mode",
                        MixedFreeze.release(freeze,proof,kind)&&!MixedFreeze.held());
                    RELEASED.incrementAndGet();
                    step(next);
                });
            });
        }
        void resume()throws Exception{
            onDb(()->new History(observed(recorder,A1),observed(recorder,A2),observed(recorder,A3)),h->{
                var one=h.one();var two=h.two();var o=h.three();
                var q=o.quote();var pair=NativeMixedWitness.paired(s,true);
                ck("fresh Fabric and MariaDB retain complete freeÃ¢â€ â€™itemÃ¢â€ â€™issued quote order and exact observed hash chain",
                    one.quote().mode()==Mode.FREE_VIRTUAL&&two.quote().mode()==Mode.ITEM_COST&&q.mode()==Mode.ISSUED_KEY
                    &&q.prior().equals(two.quote().attempt())&&two.quote().prior().equals(one.quote().attempt())
                    &&one.primary().equals(two.backup())&&two.primary().equals(o.backup())&&o.equals(NativeMixedWitness.exact(pair,q)));
                var stale=actor(s,w);stale.method_31548().method_5447(KEY_SLOT,NativeMixedWitness.nativeKey(OWNER,SERIAL));SyntheticOwner.attemptedStale(s,stale);
                ck("fresh JVM without a permit cannot write older same-UUID serial or backup replacement",
                    o.equals(NativeMixedWitness.exact(NativeMixedWitness.paired(s,false),q)));
                var restored=s.method_3760().method_14600(p);
                ck("actual stock reload keeps original gold, emerald and removed-from-new-catalog diamond, exact cost, no issued key",
                    restored.isPresent()&&marked(p,one.quote())&&marked(p,two.quote())&&marked(p,q)
                    &&count(p,ITEM_SLOT)==5&&count(p,KEY_SLOT)==0&&count(p,5)==1&&APPLICATIONS.get()==0);
                ck("reloaded exact native inventory equals canonical stock generation before credit-free recovery",
                    memory(s,p).inventory().equals(pair.primary().inventory()));
                var f=MixedFreeze.hold(s,p,q,true);
                p.method_31548().method_5447(5,new class_1799(class_1802.field_8118,4));
                ck("resumed held owner is read-only and cannot reapply native award",MixedFreeze.active(f)&&count(p,5)==1&&!MixedFreeze.stage(f)&&!SyntheticOwner.mutation(f));
                var nFree=quote(Mode.FREE_VIRTUAL,probe(40),4,q,8,pair.primary());
                var nIron=quote(Mode.ITEM_COST,probe(41),4,q,9,pair.primary());
                ck("both future modes have sufficient untouched native bases while third receipt is held",
                    NativeMixedWitness.before(pair.primary(),nFree)&&NativeMixedWitness.before(pair.primary(),nIron));
                onDb(()->finish(h,nFree,nIron),result->{
                    ck("exact active config edit and real DB restart hold pending other modes, preserve removed reward and record final pair once",result);

                    ck("actual MariaDB scoped clock keeps DAILY held at DST-aware midnight then opens that reward gate strictly after",
                        result&&DRAWS.get()==0);
                    ck("normalizing a new negative limit retains the permanent cap even long after the separate DAILY reward unlocks",result&&DRAWS.get()==0);
                    ck("configuration of a different valid daily zone cannot reinterpret the earlier pinned reward history",result&&DRAWS.get()==0);
                    ck("same durable proof and protected final receipt release only the recovered fixture ownership",
                        MixedFreeze.release(f,o,RECORDED_ONLY)&&!MixedFreeze.held());
                    ck("actual crash recovery did not reapply or rewrite any native award, cost, serial or stock file",
                        APPLICATIONS.get()==0&&o.equals(NativeMixedWitness.exact(NativeMixedWitness.paired(s,false),q))&&marked(p,one.quote())&&marked(p,two.quote())&&marked(p,q)
                        &&count(p,ITEM_SLOT)==5&&count(p,KEY_SLOT)==0);
                    ck("inactive production candidate remains without commands, EULA false",Files.readString(Path.of("eula.txt")).trim().equals("eula=false")
                        &&noOpening(s));
                    custody(h);
                });
            });
        }
        void custody(History h)throws Exception{
            var o=h.three();var q=o.quote();
            var fresh=actor(s,w);var impostor=actor(s,w);
            ck("fresh native object loads exact final stock save before regulated handoff, still without any connection",
                s.method_3760().method_14600(fresh).isPresent()&&fresh!=p&&fresh.field_13987==null
                &&SyntheticOwner.exact(s,p)&&SyntheticOwner.exact(s,fresh)&&marked(fresh,q));
            impostor.method_31548().method_5447(KEY_SLOT,NativeMixedWitness.nativeKey(OWNER,SERIAL));
            var ticket=StockCustody.ticket(s,p,fresh,o,probe(90),probe(91));
            var c=StockCustody.candidate();
            var altered=new StockCustody.Ticket(o,probe(90),probe(92),ticket.planned());
            StockCustody.fixtureRegistry(c,()->{
                ck("actual native current player map and list agree on fresh exact object, neither login nor player-world registration",
                    StockCustody.exactRegistry(c)&&s.method_3760().method_14602(OWNER)==fresh&&fresh.field_13987==null);
                SyntheticOwner.attemptedStale(s,p);SyntheticOwner.attemptedStale(s,impostor);
                s.method_3760().method_14617();
                ck("handoff and current stock save stay held before protected transfer acknowledgment",
                    !StockCustody.tryApprove(c,null)&&StockCustody.samePair(s,o.primary(),o.backup(),false));
            });
            ck("fixture closes the temporary stock registry frame before off-thread MariaDB",
                SyntheticOwner.exact(s,fresh)&&!StockCustody.exactRegistry(c));
            onDb(()->{
                if(StockCustody.approved(recorder,ticket).isPresent()||StockCustody.released(recorder,ticket).isPresent())throw new AssertionError("Unexpected seed-only stock authority");
                var forged=new StockCustody.Ticket(new Observation(q,o.backup(),o.primary()),probe(90),probe(91),ticket.planned());
                if(!refusesSql(()->StockCustody.approve(authority,forged),1452)
                    ||!refusesSql(()->StockCustody.approve(recorder,ticket),1142)
                    ||!StockCustody.approve(authority,ticket)
                    ||!refusesSql(()->StockCustody.approve(authority,altered),1062)
                    ||StockCustody.approved(recorder,altered).isPresent()
                    ||StockCustody.released(recorder,ticket).isPresent())throw new AssertionError("Custody ticket authorization/SQL ownership mismatch");
                return StockCustody.approved(recorder,ticket).orElseThrow();
            },approved->{
                ck("actual TLS SQL denies reversed origin, recorder writes, and competing successor; protected ticket matches paired real origin",approved!=null);
                ck("positive SQL transfer ticket alone cannot hand custody to a detached or absent registry owner",!StockCustody.tryApprove(c,approved));
                var readback=new AtomicReference<StockCustody.Readback>();
                StockCustody.fixtureRegistry(c,()->{
                    StockCustody.injectMapMismatch(c,impostor,()->{
                        ck("split real native map/list blocks the approved ticket and ordinary stock save",!StockCustody.tryApprove(c,approved));
                        s.method_3760().method_14617();
                    });
                    ck("split registry leaves exact canonical primary and predecessor unchanged",StockCustody.samePair(s,o.primary(),o.backup(),false));
                    fresh.method_31548().method_5447(StockCustody.HANDOFF_SLOT,new class_1799(class_1802.field_8118,4));
                    ck("right registry object with different planned whole native bytes cannot assume custody",!StockCustody.tryApprove(c,approved));
                    fresh.method_31548().method_5447(StockCustody.HANDOFF_SLOT,new class_1799(class_1802.field_8118,2));
                    ck("restore exact approved successor bytes hands off to fresh current actor once",StockCustody.tryApprove(c,approved)&&!StockCustody.tryApprove(c,approved));
                    SyntheticOwner.attemptedStale(s,p);SyntheticOwner.attemptedStale(s,impostor);
                    s.method_3760().method_14617();
                    ck("after handoff stale and unarmed current native save attempts do not rotate canonical or backup",StockCustody.samePair(s,o.primary(),o.backup(),false));
                    var verified=StockCustody.singleStockSave(c);
                    ck("one approved actual stock saveAll call yields forced whole primary plus exact former primary as backup",
                        verified.isPresent()&&StockCustody.singleStockSave(c).isEmpty()
                        &&StockCustody.samePair(s,ticket.planned(),o.primary(),false));
                    readback.set(verified.orElseThrow());
                    ck("known stock bytes alone without protected acknowledgment cannot release",!StockCustody.tryRelease(c,null));
                    s.method_3760().method_14617();
                    ck("an unacknowledged stock save does not let autosave rotate the last protected backup",StockCustody.samePair(s,ticket.planned(),o.primary(),false));
                });
                onDb(()->{
                    var witness=readback.get();
                    if(!refusesSql(()->StockCustody.confirmRelease(recorder,witness),1142)
                        ||!StockCustody.confirmRelease(authority,witness)
                        ||!refusesSql(()->StockCustody.confirmRelease(authority,witness),1062)
                        ||StockCustody.released(recorder,altered).isPresent())throw new AssertionError("Protected release authorization mismatch");
                    return StockCustody.released(recorder,ticket).orElseThrow();
                },released->{
                    ck("release is protected immutable authority tied to one exact received native pair and refuses a second or wrong-owner acknowledgment",released!=null);
                    ck("released metadata does not authorize a detached holder with no current stock identity",!StockCustody.tryRelease(c,released));
                    var actual=new AtomicReference<StockCustody.Exit>();
                    StockCustody.fixtureRegistry(c,()->{
                        StockCustody.injectMapMismatch(c,impostor,()->ck("release refuses a registry changed between off-thread ACK and main-thread revalidation",
                            !StockCustody.tryRelease(c,released)));
                        ck("SQL acknowledgment and exact saved pair release hold only for exact current stock registry",StockCustody.tryRelease(c,released)&&!StockCustody.tryRelease(c,released));
                        StockCustody.injectMapMismatch(c,impostor,()->{
                            s.method_3760().method_14617();SyntheticOwner.attemptedStale(s,impostor);
                            ck("released stock boundary refuses even the fresh object when native registry no longer agrees",StockCustody.samePair(s,ticket.planned(),o.primary(),false));
                        });
                        SyntheticOwner.attemptedStale(s,p);SyntheticOwner.attemptedStale(s,impostor);
                        ck("released stock boundary still rejects both old and substitute same UUID",StockCustody.samePair(s,ticket.planned(),o.primary(),false));
                        var normal=StockCustody.ordinarySave(c);actual.set(normal);
                        ck("current exact registered object resumes unarmed ordinary stock save without SQL award or scope token",
                            StockCustody.samePair(s,normal.hash(),ticket.planned(),false)&&marked(fresh,h.one().quote())
                            &&marked(fresh,h.two().quote())&&marked(fresh,q)&&count(fresh,ITEM_SLOT)==5&&count(fresh,KEY_SLOT)==0);
                    });
                    s.method_3760().method_14617();SyntheticOwner.attemptedStale(s,fresh);
                    ck("registered release is identity scoped, never authorizes the same now-detached object",
                        StockCustody.samePair(s,actual.get().hash(),ticket.planned(),false));
                    onDb(()->StockCustody.storeExit(authority,actual.get())&&StockCustody.readExit(recorder,o).filter(actual.get()::equals).isPresent()
                        &&scalar(recorder,"SELECT COUNT(*) FROM weighted_plan")==3&&scalar(recorder,"SELECT COUNT(*) FROM "+GAME)==3,
                    ack->{
                        ck("ordinary audit changes no opening count, quote, balance, or award; immutable stock exit observed",ack&&APPLICATIONS.get()==0&&DRAWS.get()==0);
                        thread.shutdown();
                        System.out.println("QA REAL FABRIC HALT AFTER VERIFIED STOCK RELEASE AND ORDINARY SAVE");
                        System.out.flush();Runtime.getRuntime().halt(84);
                    });
                });
            });
        }
        void verifyExit()throws Exception{
            onDb(()->{
                var q=observed(recorder,A3);
                var e=StockCustody.readExit(recorder,q).orElseThrow();
                if(StockCustody.released(recorder,e.ticket()).isEmpty()||StockCustody.approved(recorder,e.ticket()).isEmpty()
                    ||engine.record(q)!=HISTORICAL_ONLY||scalar(recorder,"SELECT COUNT(*) FROM weighted_plan")!=3
                    ||scalar(recorder,"SELECT COUNT(*) FROM "+GAME)!=3||scalar(recorder,"SELECT SUM(quantity) FROM virtual_key_balance")!=2)
                    throw new AssertionError("Lost genuine stock lineage on second restart");
                return new ExitHistory(new History(observed(recorder,A1),observed(recorder,A2),q),e);
            },state->{
                var e=state.exit();var h=state.h();
                var pair=NativeMixedWitness.paired(s,true);
                ck("second actual game and DB restart retains exact ordinary primary, approved stock backup and original historical award receipt",
                    StockCustody.samePair(s,e.hash(),e.ticket().planned(),false)&&StockCustody.stockSuccessor(pair,StockCustody.ORDINARY_SLOT,3));
                ck("actual final native player reload confirms protected mixed awards, one cost debit and both ordinary inventory slots",
                    s.method_3760().method_14600(p).isPresent()&&marked(p,h.one().quote())&&marked(p,h.two().quote())&&marked(p,h.three().quote())
                    &&count(p,ITEM_SLOT)==5&&count(p,KEY_SLOT)==0&&count(p,StockCustody.HANDOFF_SLOT)==2&&count(p,StockCustody.ORDINARY_SLOT)==3);
                SyntheticOwner.attemptedStale(s,p);
                ck("restart does not mint a detached owner from SQL history or award again",
                    StockCustody.candidate()==null&&StockCustody.samePair(s,e.hash(),e.ticket().planned(),false)&&APPLICATIONS.get()==0&&DRAWS.get()==0);
                ck("one private test fixture never installed a live command or changed the EULA",
                    noOpening(s)&&Files.readString(Path.of("eula.txt")).trim().equals("eula=false"));
                thread.shutdown();gt.method_36036();
            });
        }
        private record ExitHistory(History h,StockCustody.Exit exit){}
        private boolean refusesSql(Step<Boolean> k,int expected)throws Exception{
            try{k.run();return false;}catch(SQLException known){return known.getErrorCode()==expected;}
        }
        private boolean finish(History h,Quote nFree,Quote nIron)throws Exception{
            var one=h.one();var two=h.two();var three=h.three();var q=three.quote();
            sqlSeconds.set(T+25);
            if(engine.plan(q.with(null),catalogB,WHEN_HELD).filter(q::equals).isEmpty()||engine.reserve(q)!=ALREADY_RESERVED_ONLY
                ||engine.record(one)!=HISTORICAL_ONLY||engine.record(two)!=HISTORICAL_ONLY)return false;
            if(engine.plan(nFree,catalogB,WHEN_HELD).isPresent()||engine.plan(nIron,catalogB,WHEN_HELD).isPresent()
                ||engine.record(new Observation(q,three.backup(),three.primary()))!=HOLD)return false;
            var trigger=AUTH+"fixture_mixed_second_receipt_fail";
            exec(admin,"CREATE TRIGGER "+trigger+" BEFORE INSERT ON "+MIRROR+
                 " FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='isolated mixed second receipt refusal'");
            boolean rolled=false;
            try{engine.record(three);}catch(SQLException no){rolled=no.getErrorCode()==1644;}
            finally{exec(admin,"DROP TRIGGER "+trigger);}
            if(!rolled||scalar(recorder,"SELECT COUNT(*) FROM "+GAME)!=2||scalar(recorder,"SELECT COUNT(*) FROM "+MIRROR)!=2)return false;
            if(engine.record(three)!=RECORDED_ONLY||engine.record(three)!=HISTORICAL_ONLY||engine.reserve(q)!=HISTORICAL_ONLY)return false;
            var copy=new Quote(q.owner(),probe(50),probe(51),Mode.ISSUED_KEY,4,q.attempt(),SERIAL,10,1,three.primary(),q.other(),null);
            sqlSeconds.set(MORNING/1000-1);
            if(!engine.dailyStatus(nFree,"gold",catalogB).equals(Optional.of(new DailyStatus(MORNING-1000,MORNING,true))))return false;
            sqlSeconds.set(MORNING/1000);
            if(!engine.dailyStatus(nFree,"gold",catalogB).equals(Optional.of(new DailyStatus(MORNING,MORNING,true)))
                ||engine.eligibleWindow(nFree,catalogB).isPresent()||engine.plan(nIron,catalogB,WHEN_HELD).isPresent())return false;
            sqlSeconds.set(MORNING/1000+1);
            if(!engine.dailyStatus(nFree,"gold",catalogB).equals(Optional.of(new DailyStatus(MORNING+1000,MORNING,false)))
                ||engine.eligibleWindow(nFree,catalogB).isPresent())return false;
            // Wrong current zone gets protected approval but must not silently reinterpret the original daily duration.
            review(authority,otherZone,false);
            if(engine.dailyStatus(nFree,"gold",otherZone).isPresent())return false;
            review(authority,catalogB,false);
            sqlSeconds.set(T+90L*24*60*60);
            if(engine.eligibleWindow(nFree,catalogB).isPresent()||engine.plan(copy,catalogB,WHEN_HELD).isPresent())return false;
            if(finished(recorder,one.quote())!=(T+5)*1000||finished(recorder,two.quote())!=(T+15)*1000||finished(recorder,q)!=(T+25)*1000
                ||!one.quote().pin().before().equals(EMPTY)||!two.quote().pin().before().equals(new Window(-1,1))
                ||!q.pin().before().equals(new Window(-1,2))
                ||!q.pin().kind().finish(q.pin().before(),(T+25)*1000).equals(new Window(-1,3)))return false;
            return scalar(recorder,"SELECT COUNT(*) FROM "+INTENT)==3
                &&scalar(recorder,"SELECT COUNT(DISTINCT owner) FROM "+INTENT)==1
                &&scalar(recorder,"SELECT COUNT(DISTINCT mode) FROM "+INTENT)==3
                &&scalar(recorder,"SELECT COUNT(*) FROM "+GAME+" a JOIN "+MIRROR+" b USING(attempt,binding,primary_bytes,backup_bytes)")==3
                &&scalar(recorder,"SELECT COUNT(*) FROM weighted_plan")==3&&DRAWS.get()==0
                &&scalar(recorder,"SELECT SUM(quantity) FROM virtual_key_balance")==2
                &&scalar(recorder,"SELECT COUNT(*) FROM virtual_open_attempt")==0
                &&scalar(recorder,"SELECT COUNT(*) FROM vote_key_receipt")==0;
        }
    }
    @class_6302(method_35936=FabricGameTest.EMPTY_STRUCTURE,method_35932=300000)
    public void nativeMixedCustody(class_4516 gt)throws Exception{
        if(!Boolean.getBoolean("igs.crates.native-timer.private-qa")||!Files.readString(Path.of("eula.txt")).trim().equals("eula=false"))
            throw new IllegalStateException("disposable official GameTest required");
        Class.forName("org.mariadb.jdbc.Driver");
        var f=new Fixture(gt);
        ck("single detached synthetic owner on actual Fabric GameTest world thread with no real authentication",SyntheticOwner.exact(f.s,f.p));
        ck("separate inactive admission candidate exposes no live opening route",
            noOpening(f.s));
        var phase=System.getenv("IGS_NATIVE_PHASE");
        if("bundle-preview".equals(phase)){dev.igs.crates.preview.BundlePreviewCheck.run(f.p);f.thread.shutdown();f.gt.method_36036();return;}
        if("yaml-replay".equals(phase)){CopiedCatalogueCheck.verifyRestart(f);return;}
        if("yaml".equals(phase)){CopiedCatalogueCheck.run(f);return;}
        if(phase.startsWith("copied-save-item-repeat-")&&phase.contains("-third")){new RepeatingOpeningCheck(f,phase).go();return;}
        if((phase.startsWith("copied-save-item-chain-")||phase.startsWith("copied-save-item-repeat-"))&&!phase.endsWith("-begin")){new SecondOpeningCheck(f,phase).go();return;}
        if(phase.startsWith("copied-save-")){CopiedSaveCheck.run(f,phase);return;}
        if("item-currency".equals(phase)||"item-currency-restart".equals(phase)){ItemCurrencyCheck.run(f,phase.endsWith("restart"));return;}
        if("stock-seam".equals(phase)||"stock-seam-restart".equals(phase)){HeldStockCheck.run(f,phase.endsWith("restart"));return;}
        if("boot".equals(phase)){f.boot();return;}
        if("resume".equals(phase)){f.resume();return;}
        if("verify".equals(phase)){f.verifyExit();return;}
        throw new IllegalStateException("Unknown restricted world phase");
    }
}
