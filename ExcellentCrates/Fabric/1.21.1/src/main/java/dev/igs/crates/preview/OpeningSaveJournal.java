package dev.igs.crates.preview;

import java.nio.ByteBuffer;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import net.minecraft.*;

/**
 * Shared save/SQL bridge; no actor, native setter, commands, login shim, automatic retry or refund.
 * Writes run only in the explicitly named two-schema isolated verification database.
 */
public final class OpeningSaveJournal {
    private OpeningSaveJournal(){}
    public enum Mode { VIRTUAL, ITEM }
    public enum Reserve { FIRST, EXISTING_NO_REPLAY, HOLD }
    /** Nonserializable, one-use handoff. It exists only after the first successful reservation commits. */
    public static final class FirstTicket {
        private final Plan source;private final java.util.concurrent.atomic.AtomicBoolean used=new java.util.concurrent.atomic.AtomicBoolean();
        private FirstTicket(Plan p){source=p;}
        public boolean takeOnce(Plan p,Image before){return p!=null&&same(source,p)&&isPredecessor(p,before)&&used.compareAndSet(false,true);}
    }
    public static final class Reservation{
        private final Reserve state;private final FirstTicket first;
        private Reservation(Reserve state,Plan p){this.state=state;first=p==null?null:new FirstTicket(p);}
        public Reserve state(){return state;}public Optional<FirstTicket> first(){return Optional.ofNullable(first);}
    }
    private static final Reservation HOLD=new Reservation(Reserve.HOLD,null),EXISTING=new Reservation(Reserve.EXISTING_NO_REPLAY,null);
    public enum Finish { RECORDED, HISTORICAL_ONLY, HOLD }
    public static final class Plan {
        private final UUID owner,attempt;private final Mode mode;
        private final String binding,digest,key,material,prize,prior,priorSlots,afterSlots,realm,epoch;
        private final String lineage;
        private final List<String> ancestors;
        private final Set<String> tags;
        private final int take,before,debit,award,qty;
        private Plan(UUID o,UUID a,Mode m,String b,String d,String k,String mat,int t,int n,int debit,int award,
                     String prize,int qty,String prior,String priorSlots,String post,String realm,String epoch,String lineage){
            this.lineage=lineage;
            ancestors=lineage==null?List.of():List.of(lineage.split(",",-1));
            if(ancestors.size()>=1024||ancestors.stream().anyMatch(x->!hash(x))||new HashSet<>(ancestors).size()!=ancestors.size()||ancestors.contains(b))
                throw new IllegalArgumentException("Invalid stock ancestry");
            var names=new HashSet<String>();for(var x:ancestors)names.add("igs.copied_open."+x);tags=Set.copyOf(names);
            owner=o;attempt=a;mode=m;binding=b;digest=d;key=k;material=mat;take=t;before=n;this.debit=debit;this.award=award;
            this.prize=prize;this.qty=qty;this.prior=prior;this.priorSlots=priorSlots;afterSlots=post;this.realm=realm;this.epoch=epoch;
        }
        public int generation(){return ancestors.size()+1;}
        private String childLineage(){return lineage==null?binding:lineage+","+binding;}
        public String witnessTag(){return "igs.copied_open."+binding;} public String binding(){return binding;}
        public String prior(){return prior;}public String projected(){return afterSlots;} public Mode mode(){return mode;}
        public String rewardItem(){return prize;}public int rewardCount(){return qty;}public String material(){return material;}
        public int take(){return take;}public int before(){return before;}public int debit(){return debit;}public int award(){return award;}
    }
    public static Optional<Plan> item(ItemCurrencyPlan.Reading h,ItemCurrencyPlan.Observation predecessor){
        if(!ItemCurrencyPlan.matches(h,predecessor))return Optional.empty();
        var s=ItemCurrencyPlan.scopeOf(predecessor);var f=h.frozen();var st=s.stock();var price=f.price();
        return Optional.of(new Plan(s.owner(),s.attempt(),Mode.ITEM,f.binding(),f.digest(),price.currency(),price.material(),price.amount(),f.before(),
            s.debit(),st.slot(),f.item(),f.quantity(),st.primary(),ItemCurrencyPlan.predecessorSlots(predecessor),f.projection(),st.realm(),st.epoch(),null));
    }
    /** A later item quote can only use the witnessed output of its predecessor, not a new caller-supplied origin. */
    public static Optional<Plan> itemNext(ItemCurrencyPlan.Reading h,ItemCurrencyPlan.Observation next,Witness settled){
        var fresh=item(h,next).orElse(null);
        if(fresh==null||settled==null||settled.tagCount>=1024||!settled.after.equals(fresh.prior)
                ||!settled.plan.owner.equals(fresh.owner)||!settled.plan.afterSlots.equals(fresh.priorSlots)
                ||!settled.plan.realm.equals(fresh.realm)||!settled.plan.epoch.equals(fresh.epoch)||!settled.plan.digest.equals(fresh.digest))return Optional.empty();
        return Optional.of(new Plan(fresh.owner,fresh.attempt,fresh.mode,fresh.binding,fresh.digest,fresh.key,fresh.material,
                fresh.take,fresh.before,fresh.debit,fresh.award,fresh.prize,fresh.qty,fresh.prior,fresh.priorSlots,fresh.afterSlots,
                fresh.realm,fresh.epoch,settled.plan.childLineage()));
    }
    public static Optional<Plan> virtual(OfferJournal.HeldSnapshot h,ConfiguredOffer.QuoteBasis b,OfferJournal.StockBasis observed,
            Map<Integer,class_2487> inventory,class_7225.class_7874 registry){
        if(h==null||b==null||observed==null||registry==null)return Optional.empty();
        var t=h.terms();var candidate=new UpstreamCatalogue.Picture(t.item(),t.quantity()).nativeStack(registry);
        var check=StockOfferProbe.inspect(h,b,StockOfferProbe.PriceKind.ONE_VIRTUAL_KEY,h.owner(),h.attempt(),observed,inventory,t.reward(),candidate,registry);
        if(check.state()!=StockOfferProbe.State.MATCH_HELD_UNSETTLED)return Optional.empty();
        return Optional.of(new Plan(h.owner(),h.attempt(),Mode.VIRTUAL,h.binding(),t.digest(),t.identity().key(),"",1,0,-1,observed.slot(),
            t.item(),t.quantity(),observed.primary(),StockOfferProbe.slotDigest(inventory,-1,-1),check.projectedInventory(),observed.realm(),observed.epoch(),null));
    }
    /** The host must independently read and validate canonical native files; arbitrary maps are not a custody provider. */
    public record Image(UUID owner,String bytes,String slots,Set<String> tags){public Image{Objects.requireNonNull(owner);tags=Set.copyOf(tags);
        if(!hash(bytes)||!hash(slots))throw new IllegalArgumentException("Incomplete native snapshot");}}
    private static boolean hash(String v){return v!=null&&v.matches("[0-9a-f]{64}");}
    public static final class Witness{
        private final Plan plan;private final String after;private final int tagCount;private final Image canonical;
        private Witness(Plan p,Image actual){plan=p;canonical=actual;after=actual.bytes();tagCount=actual.tags().size();}public String after(){return after;}
        public boolean samePaidSave(Image current){return canonical.equals(current);}
        int nextGeneration(){return plan.generation()+1;}
    }
    public static boolean isPredecessor(Plan p,Image i){return p!=null&&i!=null&&p.owner.equals(i.owner())&&p.prior.equals(i.bytes())
        &&p.priorSlots.equals(i.slots())&&i.tags().size()<1024&&i.tags().stream().filter(x->x.startsWith("igs.copied_open.")).collect(java.util.stream.Collectors.toSet())
            .equals(p.tags);}
    public static Optional<Witness> verify(Plan p,Image prior,Image after){
        if(!isPredecessor(p,prior)||after==null||!p.owner.equals(after.owner())
                ||!p.prior.equals(prior.bytes())||prior.bytes().equals(after.bytes())||!p.priorSlots.equals(prior.slots())
                ||!p.afterSlots.equals(after.slots()))return Optional.empty();
        var tags=new HashSet<>(prior.tags());tags.add(p.witnessTag());
        return tags.equals(after.tags())?Optional.of(new Witness(p,after)):Optional.empty();
    }
    private static byte[] id(UUID x){return ByteBuffer.allocate(16).putLong(x.getMostSignificantBits()).putLong(x.getLeastSignificantBits()).array();}
    private static final String AUTH="igs_slot_authority_qa.";
    private static boolean lab(Connection c)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT DATABASE(),@@session.foreign_key_checks,@@session.autocommit")){
            return r.next()&&"igs_slot_custody_qa".equals(r.getString(1))&&r.getInt(2)==1&&r.getInt(3)==0;}
    }
    private static void scope(PreparedStatement s,Plan p)throws SQLException{s.setBytes(1,id(p.attempt));s.setBytes(2,id(p.owner));s.setString(3,p.binding);}
    private static final String FIELDS="mode,LOWER(HEX(digest)),price_id,material,take_n,before_n,debit_slot,award_slot,reward_item,reward_n,LOWER(HEX(prior_bytes)),LOWER(HEX(prior_slots)),LOWER(HEX(after_slots)),realm,epoch";
    private static Plan at(ResultSet r,UUID owner,UUID attempt,String binding,String parent)throws SQLException{return new Plan(owner,attempt,Mode.valueOf(r.getString(1)),binding,
        r.getString(2),r.getString(3),r.getString(4),r.getInt(5),r.getInt(6),r.getInt(7),r.getInt(8),r.getString(9),r.getInt(10),r.getString(11),r.getString(12),r.getString(13),r.getString(14),r.getString(15),parent);}
    private static Optional<Plan> load(Connection c,UUID owner,UUID attempt,boolean lock)throws SQLException{
        try(var s=c.prepareStatement("SELECT "+FIELDS+",LOWER(HEX(binding)),(SELECT l.ancestry FROM copied_open_lineage l WHERE l.attempt=copied_open_hold.attempt) FROM copied_open_hold WHERE attempt=? AND owner=?"+(lock?" FOR UPDATE":""))){
            s.setBytes(1,id(attempt));s.setBytes(2,id(owner));try(var r=s.executeQuery()){return r.next()?Optional.of(at(r,owner,attempt,r.getString(16),r.getString(17))):Optional.empty();}}
    }
    public static Optional<Plan> pendingOrHistorical(DataSource ds,UUID owner,UUID attempt)throws SQLException{
        try(var c=ds.getConnection()){c.setAutoCommit(false);try{return lab(c)?load(c,owner,attempt,false):Optional.empty();}finally{c.rollback();}}
    }
    private static boolean same(Plan a,Plan b){
        return Objects.equals(a.lineage,b.lineage)&&a.owner.equals(b.owner)&&a.attempt.equals(b.attempt)&&a.binding.equals(b.binding)&&a.mode==b.mode&&a.digest.equals(b.digest)
            &&a.key.equals(b.key)&&a.material.equals(b.material)&&a.take==b.take&&a.before==b.before&&a.debit==b.debit&&a.award==b.award&&a.prize.equals(b.prize)
            &&a.qty==b.qty&&a.prior.equals(b.prior)&&a.priorSlots.equals(b.priorSlots)&&a.afterSlots.equals(b.afterSlots)&&a.realm.equals(b.realm)&&a.epoch.equals(b.epoch);
    }
    /** Fresh only; existing rows never hand out a second inventory operation. */
    public static Reservation reserve(DataSource ds,Plan p)throws SQLException{
        if(p==null)return HOLD;
        try(var c=ds.getConnection()){c.setAutoCommit(false);
            try{
                if(!lab(c))return HOLD;
                // Serialize on the exact frozen source parent before reading any balance or inserting a hold.
                try(var s=c.prepareStatement("SELECT generation FROM weighted_plan WHERE attempt=? AND owner=? AND binding=UNHEX(?) FOR UPDATE")){
                    scope(s,p);try(var r=s.executeQuery()){if(!r.next()||r.getInt(1)!=p.generation())return HOLD;}}
                var old=load(c,p.owner,p.attempt,true).orElse(null);if(old!=null)return same(old,p)?EXISTING:HOLD;
                if(p.lineage!=null){
                    try(var t=c.prepareStatement("SELECT 1 FROM copied_open_lineage WHERE attempt=? AND owner=? AND binding=UNHEX(?) AND ancestry=? AND parent_after=UNHEX(?) LOCK IN SHARE MODE")){
                        scope(t,p);t.setString(4,p.lineage);t.setString(5,p.prior);try(var r=t.executeQuery()){if(!r.next())return HOLD;}}
                }
                // Approval is a fixture-only independent role and exact weighted binding, not possession of a native tag.
                try(var s=c.prepareStatement("SELECT 1 FROM "+AUTH+"copied_open_request q JOIN copied_item_authority a ON a.owner=q.owner WHERE q.attempt=? AND q.owner=? AND q.binding=UNHEX(?) AND a.digest=UNHEX(?) AND a.realm=? AND a.epoch=? LOCK IN SHARE MODE")){
                    scope(s,p);s.setString(4,p.digest);s.setString(5,p.realm);s.setString(6,p.epoch);try(var r=s.executeQuery()){if(!r.next())return HOLD;}}
                if(p.mode==Mode.VIRTUAL){
                    long n;try(var s=c.prepareStatement("SELECT quantity FROM virtual_key_balance WHERE player=? AND key_id=? FOR UPDATE")){
                        s.setBytes(1,id(p.owner));s.setString(2,p.key);try(var r=s.executeQuery()){if(!r.next()||(n=r.getLong(1))<1)return HOLD;}}
                    String change=n==1?"DELETE FROM virtual_key_balance":"UPDATE virtual_key_balance SET quantity=quantity-1";
                    try(var s=c.prepareStatement(change+" WHERE player=? AND key_id=? AND quantity=?")){
                        s.setBytes(1,id(p.owner));s.setString(2,p.key);s.setLong(3,n);if(s.executeUpdate()!=1)throw new SQLException("Virtual price not reserved");}
                }
                try(var s=c.prepareStatement("INSERT INTO copied_open_hold VALUES(?,?,UNHEX(?),?,UNHEX(?),?,?,?,?,?,?,?,?,UNHEX(?),UNHEX(?),UNHEX(?),?,?)")){
                    scope(s,p);s.setString(4,p.mode.name());s.setString(5,p.digest);s.setString(6,p.key);s.setString(7,p.material);s.setInt(8,p.take);s.setInt(9,p.before);s.setInt(10,p.debit);s.setInt(11,p.award);s.setString(12,p.prize);s.setInt(13,p.qty);s.setString(14,p.prior);s.setString(15,p.priorSlots);s.setString(16,p.afterSlots);s.setString(17,p.realm);s.setString(18,p.epoch);s.executeUpdate();}
                c.commit();return new Reservation(Reserve.FIRST,p);
            }finally{c.rollback();}
        }
    }
    /** Count verified paid purchases in a trailing source window: deliberately no more permissive
     * than a fixed-window cap. History must be complete and chronological, not just a count of rows. */
    static boolean canFollow(Connection c,Witness w,ItemCurrencyPlan.Scope s,String digest,String priorSlots,int period,int cap)throws SQLException{
        if(w==null||w.tagCount>=1024||!lab(c)||period<1||cap<1)return false;var p=w.plan;var stock=s.stock();
        if(p.mode!=Mode.ITEM||p.attempt.equals(s.attempt())||!p.owner.equals(s.owner())
                ||!p.realm.equals(stock.realm())||!p.epoch.equals(stock.epoch())||!p.digest.equals(digest)
                ||!p.afterSlots.equals(priorSlots)||!w.after.equals(stock.primary()))return false;
        var saved=load(c,p.owner,p.attempt,true).orElse(null);if(saved==null||!same(saved,p))return false;
        var expected=new ArrayList<>(p.ancestors);expected.add(p.binding);
        String last=null;long lastAge=Long.MAX_VALUE;int rows=0,inWindow=0;
        String key=" USING(attempt,owner,binding,prior_bytes,after_bytes) ";
        String sql="SELECT a.generation,LOWER(HEX(h.binding)),LOWER(HEX(r.prior_bytes)),LOWER(HEX(r.after_bytes)),"+
            "TIMESTAMPDIFF(MICROSECOND,GREATEST(r.recorded_at,m.recorded_at),CURRENT_TIMESTAMP(6)) "+
            "FROM copied_open_receipt r JOIN "+AUTH+"copied_open_receipt m"+key+
            "JOIN copied_open_hold h USING(attempt,owner,binding,prior_bytes) JOIN weighted_plan a USING(attempt,owner,binding) "+
            "WHERE h.owner=? AND h.realm=? AND h.epoch=? AND h.digest=UNHEX(?) ORDER BY a.generation LOCK IN SHARE MODE";
        try(var t=c.prepareStatement(sql)){
            t.setBytes(1,id(p.owner));t.setString(2,p.realm);t.setString(3,p.epoch);t.setString(4,p.digest);
            try(var r=t.executeQuery()){while(r.next()){
                long age=r.getLong(5);
                if(rows>=expected.size()||r.getLong(1)!=rows+1||!expected.get(rows).equals(r.getString(2))||age<0||age>lastAge
                        ||(rows>0&&!r.getString(3).equals(last)))return false;
                rows++;last=r.getString(4);lastAge=age;if(age<=period*1_000_000L)inWindow++;
            }}
        }
        return rows==expected.size()&&w.after.equals(last)&&inWindow<cap;
    }
    static void link(Connection c,Witness w,ItemCurrencyPlan.Scope scope,String binding)throws SQLException{
        try(var q=c.prepareStatement("INSERT INTO copied_open_lineage VALUES(?,?,UNHEX(?),?,UNHEX(?),UNHEX(?),UNHEX(?),?,?)")){
            q.setBytes(1,id(scope.attempt()));q.setBytes(2,id(scope.owner()));q.setString(3,binding);q.setBytes(4,id(w.plan.attempt));
            q.setString(5,w.plan.binding);q.setString(6,w.plan.prior);q.setString(7,w.after);q.setInt(8,w.nextGeneration());
            q.setString(9,w.plan.childLineage());q.executeUpdate();}
    }
    private static String value(Connection c,String table,Plan p)throws SQLException{
        try(var s=c.prepareStatement("SELECT LOWER(HEX(after_bytes)) FROM "+table+" WHERE attempt=? AND owner=? AND binding=UNHEX(?) AND prior_bytes=UNHEX(?) LOCK IN SHARE MODE")){
            scope(s,p);s.setString(4,p.prior);try(var r=s.executeQuery()){return r.next()?r.getString(1):null;}}
    }
    /** Complete both receipt records in one MariaDB transaction, only for a separately witnessed exact stock transition. */
    public static Finish record(DataSource ds,Witness w)throws SQLException{
        if(w==null)return Finish.HOLD;var p=w.plan;
        try(var c=ds.getConnection()){c.setAutoCommit(false);try{
            if(!lab(c))return Finish.HOLD;var known=load(c,p.owner,p.attempt,true).orElse(null);if(known==null||!same(known,p))return Finish.HOLD;
            try(var s=c.prepareStatement("SELECT active FROM "+AUTH+"gate_epoch WHERE singleton=1 AND realm=? AND epoch=? LOCK IN SHARE MODE")){
                s.setString(1,p.realm);s.setString(2,p.epoch);try(var r=s.executeQuery()){if(!r.next()||!r.getBoolean(1))return Finish.HOLD;}}
            if(!w.after.equals(value(c,AUTH+"copied_open_observed",p)))return Finish.HOLD;
            var game=value(c,"copied_open_receipt",p);var mirror=value(c,AUTH+"copied_open_receipt",p);
            if(game!=null||mirror!=null)return w.after.equals(game)&&w.after.equals(mirror)?Finish.HISTORICAL_ONLY:Finish.HOLD;
            for(String t:new String[]{"copied_open_receipt",AUTH+"copied_open_receipt"}){
                try(var s=c.prepareStatement("INSERT INTO "+t+"(attempt,owner,binding,prior_bytes,after_bytes) VALUES(?,?,UNHEX(?),UNHEX(?),UNHEX(?))")){
                    scope(s,p);s.setString(4,p.prior);s.setString(5,w.after);if(s.executeUpdate()!=1)throw new SQLException("Receipt not observed");}}
            c.commit();return Finish.RECORDED;
        }finally{c.rollback();}}
    }
}
