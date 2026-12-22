package dev.igs.crates.preview;

import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import net.minecraft.*;

/**
 * First-generation, isolated held planning only. A reviewed NightCore item-currency definition
 * plus a plain native predecessor is required; no inventory, balance, or receipt writer exists here.
 */
public final class ItemCurrencyPlan {
    private ItemCurrencyPlan(){}
    public record Scope(UUID owner,UUID attempt,OfferJournal.StockBasis stock,int debit){
        public Scope {Objects.requireNonNull(owner);Objects.requireNonNull(attempt);Objects.requireNonNull(stock);
            if(debit<0||debit>35||debit==stock.slot())throw new IllegalArgumentException("Invalid separate debit slot");}
    }
    public static final class Observation {
        private final Scope scope;private final ConfiguredOffer.QuoteBasis basis;private final int before;
        private final String prior;private final Map<String,String> forecasts;
        private Observation(Scope s,ConfiguredOffer.QuoteBasis b,int n,String p,Map<String,String> forecasts){
            scope=s;basis=b;before=n;prior=p;this.forecasts=Map.copyOf(forecasts);
        }
    }
    static Scope scopeOf(Observation o){return o.scope;}
    static String predecessorSlots(Observation o){return o.prior;}
    public record Frozen(String crate,ConfiguredOffer.ItemPrice price,String digest,String reward,String rarity,
            String item,int quantity,int before,String projection,String binding){}
    public static final class Reading {
        private final Frozen frozen;private final boolean approved;
        private Reading(Frozen f,boolean a){frozen=f;approved=a;}
        public Frozen frozen(){return frozen;}public boolean currentlyReviewed(){return approved;}
    }
    private static class_2487 nativeTag(class_7225.class_7874 reg,String item,int count,int slot){
        var stack=new UpstreamCatalogue.Picture(item,count).nativeStack(reg);
        var value=class_1799.field_51397.encodeStart(reg.method_57093(class_2509.field_11560),stack).result().orElseThrow();
        if(!(value instanceof class_2487 tag))throw new IllegalStateException("Native stack codec did not emit compound");
        var copy=tag.method_10553();copy.method_10567("Slot",(byte)slot);return copy;
    }
    /** Only called with a separately checked canonical predecessor and its actual detached inventory on the native thread. */
    public static Optional<Observation> observe(ConfiguredOffer.QuoteBasis basis,Scope scope,Map<Integer,class_2487> inv,class_7225.class_7874 reg){
        if(basis==null||scope==null||inv==null||reg==null||basis.itemPrice().isEmpty()||inv.containsKey(scope.stock().slot()))return Optional.empty();
        var price=basis.itemPrice().get();int slot=scope.debit(),award=scope.stock().slot();var stack=inv.get(slot);
        if(stack==null||!scope.stock().other().equals(StockOfferProbe.slotDigest(inv,slot,award)))return Optional.empty();
        int n=stack.method_10545("count")?stack.method_10550("count"):1;
        if(n<price.amount()||n>64||!stack.equals(nativeTag(reg,price.material(),n,slot)))return Optional.empty();
        for(var e:inv.entrySet()){
            // Single-source stack only: never choose among multiple occurrences or aggregate stacks.
            if(e.getKey()!=slot&&price.material().equals(e.getValue().method_10558("id")))return Optional.empty();
        }
        var detached=new TreeMap<>(inv);
        if(n==price.amount())detached.remove(slot);else detached.put(slot,nativeTag(reg,price.material(),n-price.amount(),slot));
        var forecasts=new HashMap<String,String>();
        for(var o:basis.options()){
            detached.put(award,nativeTag(reg,o.item(),o.quantity(),award));
            forecasts.put(o.id(),StockOfferProbe.slotDigest(detached,-1,-1));
        }
        return Optional.of(new Observation(scope,basis,n,StockOfferProbe.slotDigest(inv,-1,-1),forecasts));
    }
    private static byte[] bytes(UUID u){return ByteBuffer.allocate(16).putLong(u.getMostSignificantBits()).putLong(u.getLeastSignificantBits()).array();}
    private static String digest(String... fields){
        try{
            var h=MessageDigest.getInstance("SHA-256");
            for(var x:fields){var b=x.getBytes(StandardCharsets.UTF_8);h.update(ByteBuffer.allocate(4).putInt(b.length).array());h.update(b);}
            return HexFormat.of().formatHex(h.digest());
        }catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    private static String scopeHash(Scope s){
        var b=s.stock();return digest("igs:held-item-predecessor:v1",s.owner().toString(),s.attempt().toString(),b.lease().toString(),
            b.realm(),b.epoch(),""+b.slot(),""+s.debit(),b.primary(),b.other());
    }
    private static String binding(String scope,String prior,Frozen f){
        return digest("igs:held-item-offer:v1",scope,prior,f.crate(),f.price().currency(),f.price().material(),""+f.price().amount(),f.digest(),
            f.reward(),f.rarity(),f.item(),""+f.quantity(),""+f.before(),f.projection());
    }
    private static boolean approved(Connection c,Scope s,String digest)throws SQLException{
        try(var p=c.prepareStatement("SELECT digest FROM copied_item_authority WHERE owner=? AND realm=? AND epoch=? AND digest=UNHEX(?) LOCK IN SHARE MODE")){
            p.setBytes(1,bytes(s.owner()));p.setString(2,s.stock().realm());p.setString(3,s.stock().epoch());p.setString(4,digest);
            try(var r=p.executeQuery()){return r.next()&&!r.next();}
        }
    }
    private static Optional<Reading> read(Connection c,Scope s)throws SQLException{
        String scope=scopeHash(s);
        try(var p=c.prepareStatement("SELECT x.crate_id,x.currency_id,x.material,x.cost,LOWER(HEX(x.digest)),x.reward,x.rarity,x.item,x.quantity,x.before_count,LOWER(HEX(x.projected)),LOWER(HEX(x.binding)),LOWER(HEX(x.prior_slots)),p.pin FROM copied_item_terms x JOIN weighted_plan p USING(attempt,owner,binding) WHERE x.attempt=? AND x.owner=? AND p.scope_hash=UNHEX(?) LOCK IN SHARE MODE")){
            p.setBytes(1,bytes(s.attempt()));p.setBytes(2,bytes(s.owner()));p.setString(3,scope);
            Frozen f;
            try(var r=p.executeQuery()){
                if(!r.next())return Optional.empty();
                f=new Frozen(r.getString(1),new ConfiguredOffer.ItemPrice(r.getString(2),r.getString(3),r.getInt(4)),r.getString(5),
                    r.getString(6),r.getString(7),r.getString(8),r.getInt(9),r.getInt(10),r.getString(11),r.getString(12));
                if(!binding(scope,r.getString(13),f).equals(f.binding())||!("ITEM_CURRENCY_V1:"+f.binding()).equals(r.getString(14)))
                    throw new SQLException("Inconsistent historical item plan");
            }
            return Optional.of(new Reading(f,approved(c,s,f.digest())));
        }
    }
    /** Historical observation, never a receipt, refund, or price settlement. */
    public static Optional<Reading> history(DataSource ds,Scope scope)throws SQLException{
        try(var c=ds.getConnection()){c.setAutoCommit(false);try{return read(c,scope);}finally{c.rollback();}}
    }
    public static boolean matches(Reading held,Observation observation){
        if(held==null||!held.currentlyReviewed()||observation==null)return false;
        var f=held.frozen();var b=observation.basis;var selected=b.describe(f.reward()).orElse(null);
        return f.crate().equals(b.crate())&&f.digest().equals(b.digest())&&b.itemPrice().orElseThrow().equals(f.price())
            &&selected!=null&&selected.rarity().equals(f.rarity())&&selected.item().equals(f.item())&&selected.quantity()==f.quantity()
            &&f.before()==observation.before&&f.projection().equals(observation.forecasts.get(f.reward()))
            &&f.binding().equals(binding(scopeHash(observation.scope),observation.prior,f));
    }
    /** One eligible first-generation quote per owner. Final outcomes use only the server's random source. */
    public static Optional<Frozen> hold(DataSource ds,Observation o)throws SQLException{
        return holdInternal(ds,o,null);
    }
    /** One child per separately paid predecessor; neither a stale quote nor a native tag supplies settlement. */
    public static Optional<Frozen> holdNext(DataSource ds,Observation o,OpeningSaveJournal.Witness w)throws SQLException{
        return w==null?Optional.empty():holdInternal(ds,o,w);
    }
    private static Optional<Frozen> holdInternal(DataSource ds,Observation o,OpeningSaveJournal.Witness w)throws SQLException{
        if(o==null)return Optional.empty();
        int gen=w==null?1:w.nextGeneration();
        var s=o.scope;var b=o.basis;var price=b.itemPrice().orElseThrow();
        try(var c=ds.getConnection()){c.setAutoCommit(false);
            try{
                if(!approved(c,s,b.digest())||(w!=null&&!OpeningSaveJournal.canFollow(c,w,s,b.digest(),o.prior,b.period(),b.cap())))return Optional.empty();
                var old=read(c,s).orElse(null);
                if(old!=null)return matches(old,o)?Optional.of(old.frozen()):Optional.empty();
                // The composite unique attempts/generations also serialize competing first writers at insertion.
                try(var p=c.prepareStatement("SELECT 1 FROM weighted_plan WHERE attempt=? OR (owner=? AND generation=?) UNION ALL SELECT 1 FROM mixed_intent WHERE owner=? LIMIT 1")){
                    p.setBytes(1,bytes(s.attempt()));p.setBytes(2,bytes(s.owner()));p.setInt(3,gen);p.setBytes(4,bytes(s.owner()));try(var r=p.executeQuery()){if(r.next())return Optional.empty();}
                }
                var x=b.roll(java.util.concurrent.ThreadLocalRandom.current()::nextDouble).selected();var sh=scopeHash(s);
                var v=new Frozen(b.crate(),price,b.digest(),x.id(),x.rarity(),x.item(),x.quantity(),o.before,o.forecasts.get(x.id()),"");
                var binding=binding(sh,o.prior,v);
                try(var p=c.prepareStatement("INSERT INTO weighted_plan(attempt,owner,generation,scope_hash,pin,binding) VALUES(?,?,?,UNHEX(?),?,UNHEX(?))")){
                    p.setBytes(1,bytes(s.attempt()));p.setBytes(2,bytes(s.owner()));p.setInt(3,gen);p.setString(4,sh);p.setString(5,"ITEM_CURRENCY_V1:"+binding);p.setString(6,binding);p.executeUpdate();}
                try(var p=c.prepareStatement("INSERT INTO copied_item_terms(attempt,owner,binding,crate_id,currency_id,material,cost,digest,reward,rarity,item,quantity,before_count,prior_slots,projected) VALUES(?,?,UNHEX(?),?,?,?,?,UNHEX(?),?,?,?,?,?,UNHEX(?),UNHEX(?))")){
                    p.setBytes(1,bytes(s.attempt()));p.setBytes(2,bytes(s.owner()));p.setString(3,binding);p.setString(4,b.crate());p.setString(5,price.currency());p.setString(6,price.material());p.setInt(7,price.amount());
                    p.setString(8,b.digest());p.setString(9,x.id());p.setString(10,x.rarity());p.setString(11,x.item());p.setInt(12,x.quantity());p.setInt(13,o.before);p.setString(14,o.prior);p.setString(15,v.projection());p.executeUpdate();}
                if(w!=null)OpeningSaveJournal.link(c,w,s,binding);
                var verified=read(c,s).orElseThrow();if(!matches(verified,o))throw new SQLException("New item quote failed exact readback");
                c.commit();return Optional.of(verified.frozen());
            }finally{c.rollback();}
        }
    }
}
