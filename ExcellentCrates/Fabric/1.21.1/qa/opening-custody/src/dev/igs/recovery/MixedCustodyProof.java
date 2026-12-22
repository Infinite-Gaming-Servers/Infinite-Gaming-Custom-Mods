package dev.igs.recovery;

import java.io.*;
import dev.igs.crates.preview.ConfiguredOffer.QuoteBasis;
import dev.igs.crates.preview.OfferJournal;
import dev.igs.crates.preview.OfferJournal.Identity;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import java.util.function.LongSupplier;
import static dev.igs.recovery.WeightedPolicy.*;

/** Bounded weighted three-mode generation chain; no production or actual account route. */
final class MixedCustodyProof {
    enum Mode {FREE_VIRTUAL, ITEM_COST, ISSUED_KEY}
    enum Result {RESERVED_ONLY, ALREADY_RESERVED_ONLY, RECORDED_ONLY, HISTORICAL_ONLY, HOLD}
    static final String CARRIER="minecraft:trial_key", IRON="minecraft:iron_ingot";
    static final String CATEGORY="fixture-issued-gold", FORMAT="igs.fixture.issued.v1", ORIGIN="PRIVATE_FIXTURE_SERVER";
    static final int TAKE=3, ITEM_SLOT=0, KEY_SLOT=3;
    static final String LAB="igs_slot_custody_qa",AUTHORITIES="igs_slot_authority_qa",AUTH=AUTHORITIES+".";
    static final String REALM="isolated-slot-realm",EPOCH="isolated-slot-epoch-01";
    static final String INTENT="mixed_intent", PRE=AUTH+"mixed_admit", OBS=AUTH+"mixed_observed", GAME="mixed_receipt", MIRROR=AUTH+"mixed_receipt";
    private static final String[] TABLES={"crate_realm","crate_world_epoch","virtual_open_attempt","virtual_key_balance","slot_reservation","weighted_plan","copied_offer_terms",INTENT,GAME};
    record Quote(UUID owner,UUID attempt,UUID lease,Mode mode,long generation,UUID prior,UUID serial,
        int award,int count,String base,String other,Pin pin){
        Quote{
            if(owner==null||attempt==null||lease==null||mode==null||generation<1||(generation==1)!=(prior==null)
                ||attempt.equals(prior)||award<0||award>35||award==ITEM_SLOT||award==KEY_SLOT||!hash(base)||!hash(other))
                throw new IllegalArgumentException("Malformed bounded mixed quote");
            if(switch(mode){
                case FREE_VIRTUAL->serial!=null||count!=0;
                case ITEM_COST->serial!=null||count<TAKE||count>64;
                case ISSUED_KEY->serial==null||count!=1;
            })throw new IllegalArgumentException("Wrong mixed-mode native basis");
        }
        int debit(){return switch(mode){case FREE_VIRTUAL->-1;case ITEM_COST->ITEM_SLOT;case ISSUED_KEY->KEY_SLOT;};}
        Quote with(Pin p){return new Quote(owner,attempt,lease,mode,generation,prior,serial,award,count,base,other,p);}
        String item(){return Objects.requireNonNull(pin).item();}
        int reward(){return Objects.requireNonNull(pin).quantity();}
        String scopeHash(){return digest(false,null);}
        String binding(){if(pin==null)throw new IllegalStateException("Draft attempt has no reviewed quote");return digest(true,null);}
        private String digest(boolean reviewed,Identity offer){
            try{
                var b=new ByteArrayOutputStream();
                try(var d=new DataOutputStream(b)){
                    d.writeUTF(offer==null?(reviewed?"igs.lab.weighted-native-custody.timer-v2":"igs.lab.weighted-native-draft.timer-v2")
                        :(reviewed?"igs.copied-offer.held.v1":"igs.copied-offer.draft.v1"));d.writeUTF(mode.name());d.write(id(owner));d.write(id(attempt));d.write(id(lease));
                    d.writeUTF(REALM);d.writeUTF(EPOCH);d.writeLong(generation);d.writeBoolean(prior!=null);if(prior!=null)d.write(id(prior));
                    d.writeInt(debit());d.writeInt(count);d.writeInt(award);
                    if(reviewed)d.writeUTF(pin.wire());
                    switch(mode){
                        case FREE_VIRTUAL->{if(offer==null)d.writeUTF("normal");else{d.writeUTF(offer.crate());d.writeUTF(offer.key());d.writeInt(1);}}
                        case ITEM_COST->{d.writeUTF(IRON);d.writeInt(TAKE);}
                        case ISSUED_KEY->{d.write(id(serial));d.writeUTF(CARRIER);d.writeUTF(CATEGORY);d.writeUTF(FORMAT);d.writeUTF(ORIGIN);}
                    }
                    d.writeUTF(base);d.writeUTF(other);
                }
                return sha(b.toByteArray());
            }catch(IOException bad){throw new IllegalStateException(bad);}
        }
    }
    record Observation(Quote quote,String primary,String backup){
        Observation{
            if(quote==null||!hash(primary)||!hash(backup)||primary.equals(backup))throw new IllegalArgumentException("Malformed native hashes");
        }
    }
    record Receipt(String binding,String primary,String backup,long finished,long dailyUntil){
        boolean sameWitness(Observation o){
            return binding.equals(o.quote().binding())&&primary.equals(o.primary())&&backup.equals(o.backup());
        }
        boolean sameBytes(Receipt o){return o!=null&&binding.equals(o.binding())&&primary.equals(o.primary())&&backup.equals(o.backup());}
    }
    private enum State { NONE, EXACT, BAD }
    private record Paired(State state,Receipt value){}
    private final DataSource ds;
    private final LongSupplier fixtureSeconds;
    MixedCustodyProof(DataSource ds,LongSupplier fixtureSeconds){
        this.ds=Objects.requireNonNull(ds);this.fixtureSeconds=Objects.requireNonNull(fixtureSeconds);
    }
    private Connection open()throws SQLException{
        var c=Maria.open(ds,TABLES);
        try{
            long seconds=fixtureSeconds.getAsLong();
            if(seconds!=0){
                if(!Boolean.getBoolean("igs.crates.native-timer.private-qa")||seconds<1000000000L||seconds>2100000000L)
                    throw new SQLException("Simulation clock requires the exact isolated test lane");
                try(var s=c.createStatement()){s.execute("SET timestamp="+seconds);}
            }
            return c;
        }catch(SQLException|RuntimeException bad){try{c.close();}catch(SQLException close){bad.addSuppressed(close);}throw bad;}
    }
    private static long now(Connection c)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT CAST(UNIX_TIMESTAMP(NOW(3))*1000 AS UNSIGNED)")){
            if(!r.next()||r.getLong(1)<=0)throw new SQLException("Missing scoped MariaDB time");
            return r.getLong(1);
        }
    }
    static String sha(byte[] b){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
        catch(java.security.NoSuchAlgorithmException bad){throw new IllegalStateException(bad);}
    }
    static byte[] id(UUID x){return x==null?null:ByteBuffer.allocate(16).putLong(x.getMostSignificantBits()).putLong(x.getLeastSignificantBits()).array();}
    private static UUID uuid(byte[] x){if(x==null)return null;var b=ByteBuffer.wrap(x);return new UUID(b.getLong(),b.getLong());}
    private static boolean hash(String x){return x!=null&&x.matches("[a-f0-9]{64}");}
    private static String hex(byte[] x){return HexFormat.of().formatHex(x);}
    private static void put(PreparedStatement p)throws SQLException{if(p.executeUpdate()!=1)throw new SQLException("Expected one guarded row");}
    private static boolean qualifying(Connection c)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT DATABASE(),@@SESSION.foreign_key_checks,"
            +"(SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='"+AUTHORITIES+
            "' AND ENGINE='InnoDB' AND TABLE_NAME IN ('gate_epoch','mixed_admit','mixed_observed','mixed_receipt','mixed_issuer','weight_catalog','weight_identity'))")){
            return r.next()&&LAB.equals(r.getString(1))&&r.getInt(2)==1&&r.getInt(3)==7;
        }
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
    private static boolean admitted(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT binding FROM "+PRE+" WHERE attempt=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){return r.next()&&q.binding().equals(hex(r.getBytes(1)));}
        }
    }
    private static boolean scopedSerial(Connection c,Quote q)throws SQLException{
        if(q.mode()!=Mode.ISSUED_KEY)return true;
        try(var p=c.prepareStatement("SELECT owner,realm,epoch,key_slot,category,carrier,wire_format,origin FROM "+AUTH+
                "mixed_issuer WHERE serial=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.serial()));try(var r=p.executeQuery()){
                return r.next()&&q.owner().equals(uuid(r.getBytes(1)))&&REALM.equals(r.getString(2))&&EPOCH.equals(r.getString(3))
                    &&r.getInt(4)==KEY_SLOT&&CATEGORY.equals(r.getString(5))&&CARRIER.equals(r.getString(6))
                    &&FORMAT.equals(r.getString(7))&&ORIGIN.equals(r.getString(8));
            }
        }
    }
    private static boolean credit(Connection c,Quote q)throws SQLException{
        if(q.mode()!=Mode.FREE_VIRTUAL)return true;long n;
        try(var p=c.prepareStatement("SELECT quantity FROM virtual_key_balance WHERE player=? AND key_id='normal' LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.owner()));try(var r=p.executeQuery()){if(!r.next())return false;n=r.getLong(1);}
        }
        try(var p=c.prepareStatement("SELECT COUNT(*) FROM "+INTENT+" WHERE owner=? AND mode='FREE_VIRTUAL'")){
            p.setBytes(1,id(q.owner()));try(var r=p.executeQuery()){return r.next()&&n>r.getLong(1);}
        }
    }
    private static boolean legacy(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT 1 FROM virtual_open_attempt WHERE player=? UNION ALL SELECT 1 FROM slot_reservation WHERE owner=? LIMIT 1")){
            p.setBytes(1,id(q.owner()));p.setBytes(2,id(q.owner()));try(var r=p.executeQuery()){return r.next();}
        }
    }
    private static boolean typedAttempt(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT 1 FROM copied_offer_terms WHERE attempt=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){return r.next();}
        }
    }
    private static Quote savedPlan(Connection c,Quote q)throws SQLException{
        // A typed hold is not a legacy quote and can never proceed into that lane's inventory operations.
        if(typedAttempt(c,q))return null;
        try(var p=c.prepareStatement("SELECT scope_hash,pin,binding FROM weighted_plan WHERE attempt=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){
                if(!r.next())return null;
                if(!q.scopeHash().equals(hex(r.getBytes(1))))throw new SQLException("Attempt scoped to a different immutable draft");
                var planned=q.with(Pin.parse(r.getString(2)));
                if(!planned.binding().equals(hex(r.getBytes(3))))throw new SQLException("Weighted plan binding corrupted");
                return planned;
            }
        }
    }
    private static boolean occupiedPlan(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("SELECT 1 FROM weighted_plan WHERE owner=? AND generation=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.owner()));p.setLong(2,q.generation());try(var r=p.executeQuery()){return r.next();}
        }
    }
    private static void appendPlan(Connection c,Quote q)throws SQLException{appendPlan(c,q,q.scopeHash(),q.binding());}
    private static void appendPlan(Connection c,Quote q,String scope,String binding)throws SQLException{
        try(var p=c.prepareStatement("INSERT INTO weighted_plan(attempt,owner,generation,scope_hash,pin,binding) VALUES(?,?,?,UNHEX(?),?,UNHEX(?))")){
            p.setBytes(1,id(q.attempt()));p.setBytes(2,id(q.owner()));p.setLong(3,q.generation());
            p.setString(4,scope);p.setString(5,q.pin().wire());p.setString(6,binding);put(p);
        }
    }
    private static Optional<Set<String>> grants(Connection c,Quote q,Catalog catalog)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT LOWER(HEX(digest)) FROM "+AUTH+"weight_catalog WHERE singleton=1 LOCK IN SHARE MODE")){
            if(!r.next()||!catalog.digest().equals(r.getString(1)))return Optional.empty();
        }
        try(var p=c.prepareStatement("SELECT grants FROM "+AUTH+"weight_identity WHERE owner=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.owner()));try(var r=p.executeQuery()){return r.next()?Optional.of(roles(r.getString(1))):Optional.empty();}
        }
    }

    record DailyStatus(long dbClock,long until,boolean held){}
    private static OptionalLong historicalDue(Connection c,Quote owner,Reward r)throws SQLException{
        try(var p=c.prepareStatement("SELECT attempt FROM "+INTENT+" WHERE owner=? AND reward_name=? ORDER BY generation DESC LIMIT 1 LOCK IN SHARE MODE")){
            p.setBytes(1,id(owner.owner()));p.setString(2,r.name());
            try(var rows=p.executeQuery()){
                if(!rows.next())return OptionalLong.of(0);
                var award=read(c,uuid(rows.getBytes(1)),"attempt");
                if(award==null||!award.pin().daily().equals(r.daily()))return OptionalLong.empty();
                var state=paired(c,award);
                return state.state()==State.EXACT?OptionalLong.of(state.value().dailyUntil()):OptionalLong.empty();
            }
        }
    }
    Optional<DailyStatus> dailyStatus(Quote owner,String reward,Catalog catalog)throws SQLException {
        try(var c=open()){
            if(!qualifying(c))return Optional.empty();
            c.setAutoCommit(false);
            try{
                if(!scope(c))return Optional.empty();
                var granted=grants(c,owner,catalog);
                if(granted.isEmpty())return Optional.empty();
                var r=catalog.rewards().stream().filter(x->x.name().equals(reward)&&x.eligible(granted.get())&&x.daily().active()).findFirst();
                if(r.isEmpty())return Optional.empty();
                var earlier=historicalDue(c,owner,r.get());
                if(earlier.isEmpty())return Optional.empty();
                long at=now(c);long until=earlier.getAsLong();
                return Optional.of(new DailyStatus(at,until,r.get().daily().held(until,at)));
            }finally{c.rollback();}
        }
    }
    private record Eligibility(long now,Window window,Set<String> roles,Map<String,Long> daily){}
    private static Optional<Eligibility> authorize(Connection c,Quote draft,Catalog catalog)throws SQLException{
        if(draft==null||draft.pin()!=null||catalog==null||legacy(c,draft)||!scopedSerial(c,draft)||!credit(c,draft)
            ||draft.serial()!=null&&read(c,draft.serial(),"serial")!=null||occupiedPlan(c,draft))return Optional.empty();
        var previous=read(c,draft.owner(),"owner");
        if(!ordered(c,draft,previous))return Optional.empty();
        long now=now(c); var roles=grants(c,draft,catalog);
        if(roles.isEmpty()||catalog.rewards().stream().noneMatch(reward->reward.eligible(roles.get())))return Optional.empty();
        Window state=EMPTY;
        if(previous!=null){
            var terminal=paired(c,previous);
            if(terminal.state()!=State.EXACT||terminal.value().finished()>now||!catalog.fixed().equals(previous.pin().kind()))return Optional.empty();
            state=previous.pin().kind().finish(previous.pin().before(),terminal.value().finished()).at(now);
        }

        if(state.streak()>=catalog.fixed().amount())return Optional.empty();
        var times=new TreeMap<String,Long>();
        for(var r:catalog.rewards()){
            if(!r.eligible(roles.get()))continue;
            var until=historicalDue(c,draft,r);
            if(until.isPresent()&&!r.daily().held(until.getAsLong(),now))times.put(r.name(),until.getAsLong());
        }
        return times.isEmpty()?Optional.empty():Optional.of(new Eligibility(now,state,roles.get(),Map.copyOf(times)));
    }
    Optional<Quote> plan(Quote draft,Catalog catalog,Draw random)throws SQLException{
        if(draft==null||draft.pin()!=null)return Optional.empty();
        try(var c=open()){
            if(!qualifying(c))return Optional.empty();
            c.setAutoCommit(false);
            try{
                if(!scope(c))return Optional.empty();
                var original=savedPlan(c,draft);
                if(original!=null)return Optional.of(original); // Exact old attempt/draft remains immutable even if weights changed.
                var allowed=authorize(c,draft,catalog);
                if(allowed.isEmpty())return Optional.empty();
                var a=allowed.get();var choice=pick(catalog,a.roles(),a.window(),a.now(),a.daily(),random);
                if(choice.isEmpty())return Optional.empty();
                var reviewed=draft.with(choice.get());appendPlan(c,reviewed);c.commit();return Optional.of(reviewed);
            }finally{c.rollback();}
        }
    }
    // One held, unspent first-generation plan per synthetic owner. No upgrade or opening capability.
    Optional<Quote> planCopied(Quote draft,Identity expected,QuoteBasis basis,Draw random)throws SQLException{
        if(draft==null||draft.pin()!=null||draft.mode()!=Mode.FREE_VIRTUAL||draft.generation()!=1||expected==null)return Optional.empty();
        try(var c=open()){
            if(!qualifying(c))return Optional.empty();
            c.setAutoCommit(false);
            try{
                if(!scope(c))return Optional.empty();
                try(var p=c.prepareStatement("SELECT scope_hash,pin,binding FROM weighted_plan WHERE attempt=? AND owner=? LOCK IN SHARE MODE")){
                    p.setBytes(1,id(draft.attempt()));p.setBytes(2,id(draft.owner()));try(var r=p.executeQuery()){
                        if(r.next()){
                            if(!draft.digest(false,expected).equals(hex(r.getBytes(1))))return Optional.empty();
                            var copy=draft.with(Pin.parse(r.getString(2)));var binding=copy.digest(true,expected);
                            if(!binding.equals(hex(r.getBytes(3))))return Optional.empty();
                            var history=OfferJournal.snapshot(c,draft.attempt(),draft.owner(),binding).orElse(null);
                            if(history==null||!history.stock().equals(stock(draft)))return Optional.empty();
                            var terms=history.terms();
                            var pick=copy.pin();
                            if(terms==null||!terms.identity().equals(expected)||!terms.digest().equals(pick.digest())
                                   ||!terms.reward().equals(pick.name())||!terms.rarity().equals(pick.tier())
                                   ||!terms.item().equals(pick.item())||terms.quantity()!=pick.quantity()
                                   ||terms.cap()!=pick.kind().amount()||terms.seconds()!=pick.kind().seconds())return Optional.empty();
                            return Optional.of(copy);
                        }
                    }
                }
                if(basis==null||!basis.crate().equals(expected.crate())||!basis.key().equals(expected.key())
                        ||legacy(c,draft)||read(c,draft.owner(),"owner")!=null||occupiedPlan(c,draft))return Optional.empty();
                var rolled=dev.igs.crates.preview.HeldMenuCheck.draw(c,draft.owner(),draft.attempt(),expected,basis,stock(draft),random==null?null:random::next).orElse(null);
                if(rolled==null)return Optional.empty();
                var o=rolled.selected();
                var pin=new Pin(basis.digest(),o.rarity(),o.id(),o.item(),o.quantity(),now(c),new Fixed(basis.cap(),basis.period()),EMPTY,new Daily("-"),0);
                var held=draft.with(pin);var binding=held.digest(true,expected);
                appendPlan(c,held,draft.digest(false,expected),binding);
                OfferJournal.append(c,draft.attempt(),draft.owner(),binding,rolled);
                c.commit();return Optional.of(held);
            }finally{c.rollback();}
        }
    }
    private static OfferJournal.StockBasis stock(Quote q){return new OfferJournal.StockBasis(q.lease(),REALM,EPOCH,q.award(),q.base(),q.other());}
    Optional<OfferJournal.HeldSnapshot> inspectHeld(Quote draft,Identity expected)throws SQLException{
        var q=planCopied(draft,expected,null,null).orElse(null);if(q==null)return Optional.empty();
        try(var c=open()){
            if(!qualifying(c))return Optional.empty();c.setAutoCommit(false);
            try{if(!scope(c))return Optional.empty();
                return OfferJournal.snapshot(c,q.attempt(),q.owner(),q.digest(true,expected))
                    .filter(x->x.stock().equals(stock(q))&&x.terms().identity().equals(expected));
            }finally{c.rollback();}
        }
    }
    Optional<Window> eligibleWindow(Quote draft,Catalog catalog)throws SQLException{
        try(var c=open()){
            if(!qualifying(c))return Optional.empty();
            c.setAutoCommit(false);
            try{return scope(c)?authorize(c,draft,catalog).map(Eligibility::window):Optional.empty();}
            finally{c.rollback();}
        }
    }
    static Quote read(Connection c,UUID value,String by)throws SQLException{
        if(!Set.of("attempt","serial","owner").contains(by))throw new IllegalArgumentException("Unknown mixed lookup");
        try(var p=c.prepareStatement("SELECT * FROM "+INTENT+" WHERE "+by+"=?"+
            ("owner".equals(by)?" ORDER BY generation DESC LIMIT 1":"")+" LOCK IN SHARE MODE")){
            p.setBytes(1,id(value));try(var r=p.executeQuery()){
                if(!r.next())return null;
                var q=new Quote(uuid(r.getBytes("owner")),uuid(r.getBytes("attempt")),uuid(r.getBytes("lease_id")),Mode.valueOf(r.getString("mode")),
                    r.getLong("generation"),uuid(r.getBytes("prior")),uuid(r.getBytes("serial")),r.getInt("award_slot"),r.getInt("start_count"),
                    hex(r.getBytes("base")),hex(r.getBytes("others")),Pin.parse(r.getString("pin")));
                if(!q.binding().equals(hex(r.getBytes("binding")))||!REALM.equals(r.getString("realm"))||!EPOCH.equals(r.getString("epoch"))
                    ||q.debit()!=r.getInt("debit_slot")||!q.item().equals(r.getString("reward_item"))||q.reward()!=r.getInt("reward_quantity")||!q.pin().name().equals(r.getString("reward_name")))
                    throw new SQLException("Corrupt mixed quote scope");
                return q;
            }
        }
    }
    private static Receipt seen(Connection c,String lane,Quote q)throws SQLException{
        if(!Set.of(OBS,GAME,MIRROR).contains(lane))throw new IllegalArgumentException("Unknown evidence lane");
        try(var p=c.prepareStatement("SELECT binding,primary_bytes,backup_bytes,"+(lane.equals(OBS)?"-1, -1":"finished,daily_until")+" FROM "+lane+" WHERE attempt=? LOCK IN SHARE MODE")){
            p.setBytes(1,id(q.attempt()));try(var r=p.executeQuery()){
                return r.next()?new Receipt(hex(r.getBytes(1)),hex(r.getBytes(2)),hex(r.getBytes(3)),r.getLong(4),r.getLong(5)):null;
            }
        }
    }
    private static Paired paired(Connection c,Quote q)throws SQLException{
        var a=seen(c,GAME,q);var b=seen(c,MIRROR,q);
        if(a==null&&b==null)return new Paired(State.NONE,null);
        if(a==null||!a.equals(b)||!q.binding().equals(a.binding())||!q.base().equals(a.backup())||q.base().equals(a.primary())
             ||a.finished()<q.pin().chosen()||a.dailyUntil()!=q.pin().daily().next(a.finished())||!a.sameBytes(seen(c,OBS,q))||!q.equals(savedPlan(c,q))||!admitted(c,q)||!scopedSerial(c,q))return new Paired(State.BAD,null);
        return new Paired(State.EXACT,a);
    }
    private static boolean ordered(Connection c,Quote next,Quote latest)throws SQLException{
        if(latest==null)return next.generation()==1&&next.prior()==null;
        if(latest.generation()==Long.MAX_VALUE||next.generation()!=latest.generation()+1||!latest.attempt().equals(next.prior()))return false;
        var prior=paired(c,latest);
        return prior.state()==State.EXACT&&next.base().equals(prior.value().primary());
    }
    private static void intent(Connection c,Quote q)throws SQLException{
        try(var p=c.prepareStatement("INSERT INTO "+INTENT+"(attempt,owner,serial,prior,realm,epoch,generation,mode,debit_slot,award_slot,"
            
            +"start_count,reward_item,reward_quantity,reward_name,pin,base,others,lease_id,binding) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,UNHEX(?),UNHEX(?),?,UNHEX(?))")){
            p.setBytes(1,id(q.attempt()));p.setBytes(2,id(q.owner()));p.setBytes(3,id(q.serial()));p.setBytes(4,id(q.prior()));
            p.setString(5,REALM);p.setString(6,EPOCH);p.setLong(7,q.generation());p.setString(8,q.mode().name());
            p.setInt(9,q.debit());p.setInt(10,q.award());p.setInt(11,q.count());p.setString(12,q.item());p.setInt(13,q.reward());p.setString(14,q.pin().name());p.setString(15,q.pin().wire());
            p.setString(16,q.base());p.setString(17,q.other());p.setBytes(18,id(q.lease()));p.setString(19,q.binding());put(p);
        }
    }
    private static void append(Connection c,String lane,Quote q,Receipt r)throws SQLException{
        if(!Set.of(GAME,MIRROR).contains(lane))throw new IllegalArgumentException("Not a paired receipt");
        try(var p=c.prepareStatement("INSERT INTO "+lane+"(attempt,binding,primary_bytes,backup_bytes,finished,daily_until) VALUES(?,UNHEX(?),UNHEX(?),UNHEX(?),?,?)")){
            p.setBytes(1,id(q.attempt()));p.setString(2,r.binding());p.setString(3,r.primary());p.setString(4,r.backup());p.setLong(5,r.finished());p.setLong(6,r.dailyUntil());put(p);
        }
    }
    Result reserve(Quote q)throws SQLException{
        if(q==null||q.pin()==null)return Result.HOLD;
        try(var c=open()){
            if(!qualifying(c))return Result.HOLD;
            c.setAutoCommit(false);
            try{
                if(!scope(c)||legacy(c,q)||!admitted(c,q)||!scopedSerial(c,q)||!q.equals(savedPlan(c,q)))return Result.HOLD;
                var same=read(c,q.attempt(),"attempt");
                if(same!=null){
                    if(!same.equals(q))return Result.HOLD;
                    return switch(paired(c,q).state()){
                        case NONE->Result.ALREADY_RESERVED_ONLY;
                        case EXACT->Result.HISTORICAL_ONLY;
                        case BAD->Result.HOLD;
                    };
                }
                if(!ordered(c,q,read(c,q.owner(),"owner"))||!credit(c,q)||q.serial()!=null&&read(c,q.serial(),"serial")!=null)return Result.HOLD;
                intent(c,q);c.commit();return Result.RESERVED_ONLY;
            }finally{c.rollback();}
        }
    }
    Result record(Observation o)throws SQLException{
        if(o==null||o.quote().pin()==null)return Result.HOLD;
        try(var c=open()){
            if(!qualifying(c))return Result.HOLD;
            c.setAutoCommit(false);
            try{
                var q=o.quote();
                if(!scope(c)||legacy(c,q)||!q.equals(read(c,q.attempt(),"attempt"))||!admitted(c,q)||!scopedSerial(c,q)||!q.equals(savedPlan(c,q))||!q.base().equals(o.backup()))
                    return Result.HOLD;
                var observed=seen(c,OBS,q);
                if(observed==null||!observed.sameWitness(o))return Result.HOLD;
                var p=paired(c,q);
                if(p.state()==State.BAD)return Result.HOLD;
                if(p.state()==State.EXACT)return p.value().sameWitness(o)?Result.HISTORICAL_ONLY:Result.HOLD;
                long time=now(c);
                if(time<q.pin().chosen()||!q.equals(read(c,q.owner(),"owner")))return Result.HOLD;
                var exact=new Receipt(q.binding(),o.primary(),o.backup(),time,q.pin().daily().next(time));
                q.pin().kind().finish(q.pin().before(),time);
                append(c,GAME,q,exact);append(c,MIRROR,q,exact);
                if(paired(c,q).state()!=State.EXACT)throw new SQLException("Mixed receipt is incomplete");
                c.commit();return Result.RECORDED_ONLY;
            }finally{c.rollback();}
        }
    }
}
