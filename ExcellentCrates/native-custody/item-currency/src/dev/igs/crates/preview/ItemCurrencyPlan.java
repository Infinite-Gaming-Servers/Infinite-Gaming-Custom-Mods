package dev.igs.crates.preview;

import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import net.minecraft.nbt.CompoundTag;
import dev.igs.recovery.Maria;

/**
 * First-generation, isolated held planning only. A reviewed NightCore item-currency definition
 * plus a plain native predecessor is required; no inventory, balance, or receipt writer exists here.
 */
public final class ItemCurrencyPlan {
    private final DataSource writer,reader;
    private ItemCurrencyPlan(DataSource w,DataSource r){writer=w;reader=r;}
    public static ItemCurrencyPlan verifiedLocal(int port,String writePassword,String readPassword,String ca){
        if(port<1||port>65535)throw new IllegalArgumentException("Invalid isolated port");
        String db="localhost:"+port+"/igs_slot_custody_qa";
        return new ItemCurrencyPlan(Maria.verifiedTls(db,"currency_plan",writePassword,ca),Maria.verifiedTls(db,"currency_read",readPassword,ca));
    }
    public record StockBasis(UUID lease,String realm,String epoch,int slot,String primary,String other){
        public StockBasis{if(lease==null||!"isolated-slot-realm".equals(realm)||!"isolated-slot-epoch-01".equals(epoch)||slot<0||slot>35||primary==null||!primary.matches("[a-f0-9]{64}")||other==null||!other.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Unqualified stock basis");}
    }
    public record Scope(UUID owner,UUID attempt,StockBasis stock,int debit){
        public Scope {Objects.requireNonNull(owner);Objects.requireNonNull(attempt);Objects.requireNonNull(stock);
            if(debit<0||debit>35||debit==stock.slot())throw new IllegalArgumentException("Invalid separate debit slot");}
    }
    public static final class Observation {
        private final Scope scope;private final ItemOffer.QuoteBasis basis;private final int before;
        private final String prior;private final Map<String,String> forecasts;
        private Observation(Scope s,ItemOffer.QuoteBasis b,int n,String p,Map<String,String> forecasts){
            scope=s;basis=b;before=n;prior=p;this.forecasts=Map.copyOf(forecasts);
        }
    }
    public record Frozen(String crate,ItemOffer.ItemPrice price,String digest,String reward,String rarity,
            String item,int quantity,int before,String projection,String binding){}
    public static final class Reading {
        private final Frozen frozen;private final boolean approved;
        private Reading(Frozen f,boolean a){frozen=f;approved=a;}
        public Frozen frozen(){return frozen;}public boolean currentlyReviewed(){return approved;}
    }
    private static CompoundTag nativeTag(StockWire wire,String item,int count,int slot){
        var tag=wire.plain(item,count);if(tag==null||!item.equals(tag.getString("id")))throw new IllegalStateException("Missing canonical plain stack");
        var copy=tag.copy();copy.putByte("Slot",(byte)slot);return copy;
    }
    /** The stock UUID, raw byte hash, and companion digest are verified before producing candidate projections. */
    public static Optional<Observation> observe(ItemOffer.QuoteBasis basis,Scope scope,NativeStockProjection.Image image,StockWire wire){
        if(basis==null||scope==null||image==null||wire==null||basis.itemPrice().isEmpty()||!image.owner().equals(scope.owner())||
          !image.primary().equals(scope.stock().primary())||image.occupied(scope.stock().slot()))return Optional.empty();
        int debit=scope.debit(),award=scope.stock().slot();if(!image.companions(debit,award).equals(scope.stock().other()))return Optional.empty();
        var inv=image.detachedRows();var stack=inv.get(debit);if(stack==null)return Optional.empty();
        var price=basis.itemPrice().orElseThrow();int count=stack.contains("Count")?stack.getByte("Count"):(stack.contains("count")?stack.getInt("count"):1);
        if(count<price.amount()||count>64||!stack.equals(nativeTag(wire,price.material(),count,debit)))return Optional.empty();
        for(var e:inv.entrySet())if(e.getKey()!=debit&&price.material().equals(e.getValue().getString("id")))return Optional.empty();
        if(count==price.amount())inv.remove(debit);else inv.put(debit,nativeTag(wire,price.material(),count-price.amount(),debit));
        var forecasts=new HashMap<String,String>();for(var opt:basis.options()){
            inv.put(award,nativeTag(wire,opt.item(),opt.quantity(),award));forecasts.put(opt.id(),NativeStockProjection.digest(inv,-1));
        }
        return Optional.of(new Observation(scope,basis,count,image.inventory(),forecasts));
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
    static Scope scopeOf(Observation o){return o.scope;}
    static ItemOffer.QuoteBasis basisOf(Observation o){return o.basis;}
    static String predecessorSlots(Observation o){return o.prior;}
    static Optional<Reading> read(Connection c,Scope s)throws SQLException{
        String scope=scopeHash(s);
        try(var p=c.prepareStatement("SELECT x.crate_id,x.currency_id,x.material,x.cost,LOWER(HEX(x.digest)),x.reward,x.rarity,x.item,x.quantity,x.before_count,LOWER(HEX(x.projected)),LOWER(HEX(x.binding)),LOWER(HEX(x.prior_slots)),p.pin FROM copied_item_terms x JOIN weighted_plan p USING(attempt,owner,binding) WHERE x.attempt=? AND x.owner=? AND p.scope_hash=UNHEX(?) LOCK IN SHARE MODE")){
            p.setBytes(1,bytes(s.attempt()));p.setBytes(2,bytes(s.owner()));p.setString(3,scope);
            Frozen f;
            try(var r=p.executeQuery()){
                if(!r.next())return Optional.empty();
                f=new Frozen(r.getString(1),new ItemOffer.ItemPrice(r.getString(2),r.getString(3),r.getInt(4)),r.getString(5),
                    r.getString(6),r.getString(7),r.getString(8),r.getInt(9),r.getInt(10),r.getString(11),r.getString(12));
                if(!binding(scope,r.getString(13),f).equals(f.binding())||!("ITEM_CURRENCY_V1:"+f.binding()).equals(r.getString(14)))
                    throw new SQLException("Inconsistent historical item plan");
            }
            return Optional.of(new Reading(f,approved(c,s,f.digest())));
        }
    }
    /** Historical observation, never a receipt, refund, or price settlement. */
    public Optional<Reading> history(Scope scope)throws SQLException{
        try(var c=reader.getConnection()){c.setReadOnly(true);c.setAutoCommit(false);try{return read(c,scope);}finally{c.rollback();}}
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
    public Optional<Frozen> hold(Observation o)throws SQLException{
        if(o==null)return Optional.empty();
        var s=o.scope;var b=o.basis;var price=b.itemPrice().orElseThrow();
        try(var c=writer.getConnection()){c.setAutoCommit(false);
            try{
                try(var lock=c.prepareStatement("SELECT realm FROM crate_realm WHERE singleton=1 FOR UPDATE");var row=lock.executeQuery()){
                    if(!row.next()||!s.stock().realm().equals(row.getString(1)))return Optional.empty();
                }
                if(!approved(c,s,b.digest()))return Optional.empty();
                var old=read(c,s).orElse(null);
                if(old!=null)return matches(old,o)?Optional.of(old.frozen()):Optional.empty();
                // The composite unique attempts/generations also serialize competing first writers at insertion.
                try(var p=c.prepareStatement("SELECT 1 FROM weighted_plan WHERE attempt=? OR (owner=? AND generation=1) UNION ALL SELECT 1 FROM mixed_intent WHERE owner=? UNION ALL SELECT 1 FROM slot_reservation WHERE owner=? UNION ALL SELECT 1 FROM virtual_open_attempt WHERE player=? LIMIT 1")){
                    p.setBytes(1,bytes(s.attempt()));p.setBytes(2,bytes(s.owner()));p.setBytes(3,bytes(s.owner()));p.setBytes(4,bytes(s.owner()));p.setBytes(5,bytes(s.owner()));try(var r=p.executeQuery()){if(r.next())return Optional.empty();}
                }
                var x=b.roll(java.util.concurrent.ThreadLocalRandom.current()::nextDouble).selected();var sh=scopeHash(s);
                var v=new Frozen(b.crate(),price,b.digest(),x.id(),x.rarity(),x.item(),x.quantity(),o.before,o.forecasts.get(x.id()),"");
                var binding=binding(sh,o.prior,v);
                try(var p=c.prepareStatement("INSERT INTO weighted_plan(attempt,owner,generation,scope_hash,pin,binding) VALUES(?,?,1,UNHEX(?),?,UNHEX(?))")){
                    p.setBytes(1,bytes(s.attempt()));p.setBytes(2,bytes(s.owner()));p.setString(3,sh);p.setString(4,"ITEM_CURRENCY_V1:"+binding);p.setString(5,binding);p.executeUpdate();}
                try(var p=c.prepareStatement("INSERT INTO copied_item_terms(attempt,owner,binding,crate_id,currency_id,material,cost,digest,reward,rarity,item,quantity,before_count,prior_slots,projected) VALUES(?,?,UNHEX(?),?,?,?,?,UNHEX(?),?,?,?,?,?,UNHEX(?),UNHEX(?))")){
                    p.setBytes(1,bytes(s.attempt()));p.setBytes(2,bytes(s.owner()));p.setString(3,binding);p.setString(4,b.crate());p.setString(5,price.currency());p.setString(6,price.material());p.setInt(7,price.amount());
                    p.setString(8,b.digest());p.setString(9,x.id());p.setString(10,x.rarity());p.setString(11,x.item());p.setInt(12,x.quantity());p.setInt(13,o.before);p.setString(14,o.prior);p.setString(15,v.projection());p.executeUpdate();}
                var verified=read(c,s).orElseThrow();if(!matches(verified,o))throw new SQLException("New item quote failed exact readback");
                c.commit();return Optional.of(verified.frozen());
            }finally{c.rollback();}
        }
    }
}
