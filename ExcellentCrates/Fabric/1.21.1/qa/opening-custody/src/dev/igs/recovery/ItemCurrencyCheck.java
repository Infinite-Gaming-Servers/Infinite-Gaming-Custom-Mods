package dev.igs.recovery;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import dev.igs.crates.preview.*;
import net.minecraft.*;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.WeightedOpeningGameTest.checkNew;

/** Source-shaped NightCore currency; no login, withdrawal, or delivery. */
final class ItemCurrencyCheck {
    static final UUID OWNER=SyntheticOwner.OWNER,ATTEMPT=new UUID(0x435552L,1),LEASE=new UUID(0x435552L,2);
    static final String PROVIDER="Items:\n  igs_metal:\n    Tag:\n      DataVersion: 4556\n      Value: '{id:\"minecraft:iron_ingot\",count:1}'\n";
    static final String CRATE=CopiedCatalogueCheck.HEAD.replace("key, Key: normal, Amount: 1","currency, Currency: igs_metal, Amount: 3.0")+CopiedCatalogueCheck.row("gem","rare",1,"diamond",4);
    private static class_2487 tag(String item,int n,int slot){var t=new class_2487();t.method_10582("id",item);t.method_10569("count",n);t.method_10567("Slot",(byte)slot);return t;}
    final WeightedOpeningGameTest.Fixture f;final Path dir,crate,provider;final ConfiguredOffer.QuoteBasis offer,changedCost,changedReward,changedUnit,virtual;
    final Map<Integer,class_2487> inv;final NativeMixedWitness.Image image;final ItemCurrencyPlan.Scope scope;final ItemCurrencyPlan.Observation seen;
    ConfiguredOffer.QuoteBasis source(String yaml,String currency)throws Exception{
        Files.writeString(crate,yaml);Files.writeString(provider,currency);return ConfiguredOffer.readItemCurrency(dir,"garden",f.s.method_30611()).orElseThrow();
    }
    boolean refuses(String yaml,String currency,String reason)throws Exception{
        try{source(yaml,currency);return false;}catch(IllegalArgumentException bad){return bad.getMessage().endsWith(reason);}
    }
    ItemCurrencyCheck(WeightedOpeningGameTest.Fixture f,boolean replay)throws Exception{
        this.f=f;dir=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"igs-item-copy-").toRealPath();
        crate=Files.createDirectory(dir.resolve("crates")).resolve("garden.yml");provider=dir.resolve("currencies.yml");
        var keys=Files.createDirectory(dir.resolve("keys"));Files.writeString(keys.resolve("normal.yml"),"Name: Normal Key\nVirtual: true\n");
        Files.writeString(dir.resolve("config.yml"),CopiedCatalogueCheck.SETTINGS);
        Files.writeString(crate,CopiedCatalogueCheck.HEAD+CopiedCatalogueCheck.row("gem","rare",1,"diamond",4));
        virtual=ConfiguredOffer.read(dir,"garden",f.s.method_30611()).orElseThrow();
        offer=source(CRATE,PROVIDER);changedCost=source(CRATE.replace("3.0","4.0"),PROVIDER);
        changedReward=source(CRATE.replace("count:4","count:5"),PROVIDER);changedUnit=source(CRATE,PROVIDER.replace("iron_ingot","gold_ingot"));
        if(!replay){
            checkNew("IC01 crate currency ID joins actual NightCore item tag, with no key-price equivalence",offer.itemPrice().orElseThrow().equals(new ConfiguredOffer.ItemPrice("igs_metal",IRON,3))&&!offer.digest().equals(virtual.digest()));
            checkNew("IC02 unknown provider ID cannot borrow a key or infer material",refuses(CRATE,PROVIDER.replace("igs_metal:","igs_other:"),"UNKNOWN_ITEM_CURRENCY"));
            checkNew("IC03 fractional fee is not rounded",refuses(CRATE.replace("3.0","2.5"),PROVIDER,"CURRENCY_AMOUNT"));
            checkNew("IC04 arbitrary Type item is not an upstream currency cost",refuses(CRATE.replace("Type: currency","Type: item"),PROVIDER,"NOT_CURRENCY"));
            checkNew("IC05 duplicate external provider ID refused",refuses(CRATE,PROVIDER+"Currencies:\n  igs_metal: {}\n","CURRENCY_COLLISION"));
            checkNew("IC06 currency with metadata is not ordinary iron",refuses(CRATE,PROVIDER.replace("count:1","count:1,components:{}"),"ITEM_META"));
            checkNew("IC07 wrong provider data version refused",refuses(CRATE,PROVIDER.replace("4556","4500"),"ITEM_DATA_VERSION"));
            checkNew("IC08 source fee, reward count and provider material independently change terms",Set.of(offer.digest(),changedCost.digest(),changedReward.digest(),changedUnit.digest()).size()==4);
        }
        if(replay){if(f.s.method_3760().method_14600(f.p).isEmpty())throw new AssertionError("Missing saved synthetic actor");}
        else{
            if(Files.exists(NativeMixedWitness.primary(f.s)))throw new AssertionError("Fresh scope required");
            f.p.method_31548().method_5447(ITEM_SLOT,new class_1799(class_1802.field_8620,8));
            f.p.method_31548().method_5447(KEY_SLOT,NativeMixedWitness.nativeKey(OWNER,WeightedOpeningGameTest.SERIAL));
            if(!SyntheticOwner.baseline(f.s,f.p))throw new AssertionError("Stock baseline missing");
        }
        image=NativeMixedWitness.baseline(f.s,true);inv=image.inventory();
        if(!OWNER.equals(image.doc().method_25926("UUID"))||!inv.equals(StockCustody.memory(f.s,f.p).inventory()))throw new AssertionError("Native baseline mismatch");
        scope=scoped(inv);seen=observe(offer,scope,inv).orElseThrow();
    }
    ItemCurrencyPlan.Scope scoped(Map<Integer,class_2487> m){return new ItemCurrencyPlan.Scope(OWNER,ATTEMPT,new OfferJournal.StockBasis(LEASE,REALM,EPOCH,2,image.hash(),StockOfferProbe.slotDigest(m,0,2)),0);}
    Optional<ItemCurrencyPlan.Observation> observe(ConfiguredOffer.QuoteBasis b,ItemCurrencyPlan.Scope s,Map<Integer,class_2487> m){return ItemCurrencyPlan.observe(b,s,m,f.s.method_30611());}
    void cases(boolean replay)throws Exception{
        if(!replay){
            var a=new TreeMap<>(inv);a.put(0,tag(IRON,2,0));checkNew("IC09 insufficient slot rejects despite separate tagged key",observe(offer,scope,a).isEmpty());
            a.put(0,tag("minecraft:gold_ingot",8,0));checkNew("IC10 wrong actual material or virtual quote cannot pay",observe(offer,scope,a).isEmpty()&&observe(virtual,scope,inv).isEmpty());
            var labeled=inv.get(0).method_10553();labeled.method_10566("components",new class_2487());a.put(0,labeled);
            checkNew("IC11 equal material and quantity with noncanonical metadata refused",observe(offer,scope,a).isEmpty());
            a=new TreeMap<>(inv);a.put(2,tag("minecraft:diamond",1,2));checkNew("IC12 occupied output is never overwritten",observe(offer,scope,a).isEmpty());
            a=new TreeMap<>(inv);a.put(4,tag(IRON,7,4));checkNew("IC13 ambiguous split stack held even with matching companion hash",observe(offer,scoped(a),a).isEmpty());
            a=new TreeMap<>(inv);a.remove(3);checkNew("IC14 missing companion serialized key invalidates predecessor",observe(offer,scope,a).isEmpty());
        }
        var changed=observe(changedCost,scope,inv).orElseThrow();var later=observe(changedReward,scope,inv).orElseThrow();
        var expected=new TreeMap<>(inv);expected.put(0,tag(IRON,5,0));expected.put(2,tag("minecraft:diamond",4,2));
        String projected=StockOfferProbe.slotDigest(expected,-1,-1);
        f.onDb(()->{
            if(replay){
                var h=ItemCurrencyPlan.history(f.recorder,scope).orElseThrow();
                checkNew("IC21 restarted Fabric and crashed/restarted MariaDB retain exact historical material fee and prize but no current approval",!h.currentlyReviewed()&&h.frozen().projection().equals(projected)&&h.frozen().before()==8&&h.frozen().price().amount()==3&&h.frozen().quantity()==4);
                checkNew("IC22 newly approved altered catalogue cannot replace previous draw, nor can stale original retry",ItemCurrencyPlan.hold(f.recorder,later).isEmpty()&&ItemCurrencyPlan.hold(f.recorder,seen).isEmpty());
                HeldBridgeCheck.review(f.authority,offer.digest());
                checkNew("IC23 reapproval returns exact same held binding without spending",ItemCurrencyPlan.hold(f.recorder,seen).orElseThrow().equals(h.frozen()));
            }else{
                WeightedOpeningGameTest.seed(f.issuer,f.admin);
                checkNew("IC15 authentic stock and two virtual keys alone do not authorize a new hold",ItemCurrencyPlan.hold(f.recorder,seen).isEmpty());
                try(var c=f.authority.getConnection();var x=c.prepareStatement("INSERT INTO "+AUTH+"weight_catalog VALUES(1,UNHEX(?))");var y=c.prepareStatement("INSERT INTO "+AUTH+"weight_identity VALUES(?,'-')")){
                    x.setString(1,offer.digest());x.executeUpdate();y.setBytes(1,id(OWNER));y.executeUpdate();}
                try(var c=f.admin.getConnection();var t=c.createStatement()){
                    t.execute("ALTER TABLE copied_item_terms ADD CONSTRAINT fixture_reject CHECK(cost<3)");
                    boolean denied=false;try{ItemCurrencyPlan.hold(f.recorder,seen);}catch(SQLException ex){if(ex.getErrorCode()!=4025)throw ex;denied=true;}
                    checkNew("IC16 second SQL insert failure rolls back the earlier weighted plan",denied&&HeldBridgeCheck.count(f.recorder,"weighted_plan",OWNER)==0);
                    t.execute("ALTER TABLE copied_item_terms DROP CONSTRAINT fixture_reject");}
                var frozen=ItemCurrencyPlan.hold(f.recorder,seen).orElseThrow();var h=ItemCurrencyPlan.history(f.recorder,scope).orElseThrow();
                checkNew("IC17 joined frozen plan projects eight-to-five iron and four diamonds in nominated slot",frozen.equals(h.frozen())&&frozen.projection().equals(projected)&&frozen.price().equals(offer.itemPrice().orElseThrow())&&"gem".equals(frozen.reward())&&ItemCurrencyPlan.matches(h,seen));
                checkNew("IC18 original binding describes neither a different fee nor a different reward",!ItemCurrencyPlan.matches(h,changed)&&!ItemCurrencyPlan.matches(h,later));
                checkNew("IC19 other owner or attempt cannot read retained source identity",ItemCurrencyPlan.history(f.recorder,new ItemCurrencyPlan.Scope(new UUID(1,2),ATTEMPT,scope.stock(),0)).isEmpty()&&ItemCurrencyPlan.history(f.recorder,new ItemCurrencyPlan.Scope(OWNER,new UUID(1,3),scope.stock(),0)).isEmpty());
                HeldBridgeCheck.review(f.authority,changedReward.digest());var old=ItemCurrencyPlan.history(f.recorder,scope).orElseThrow();
                checkNew("IC20 withdrawal preserves exact historical choice but denies current projection",old.frozen().equals(frozen)&&!old.currentlyReviewed()&&!ItemCurrencyPlan.matches(old,seen));
            }
            return true;
        },ok->{
            if(!image.hash().equals(NativeMixedWitness.baseline(f.s,false).hash())||!inv.equals(StockCustody.memory(f.s,f.p).inventory()))throw new AssertionError("Planning changed actual inventory");
            if(!replay){System.out.println("QA REAL FABRIC HALT AFTER READ-ONLY ITEM CURRENCY");System.out.flush();Runtime.getRuntime().halt(86);}
            checkNew("IC24 actual canonical save retains eight iron, exact separate serialized key and empty award slot",f.p.method_31548().method_5438(0).method_7947()==8&&f.p.method_31548().method_5438(2).method_7960()&&!f.p.method_31548().method_5438(3).method_7960());
            f.thread.shutdown();f.gt.method_36036();
        });
    }
    static void run(WeightedOpeningGameTest.Fixture f,boolean replay)throws Exception{new ItemCurrencyCheck(f,replay).cases(replay);}
}
