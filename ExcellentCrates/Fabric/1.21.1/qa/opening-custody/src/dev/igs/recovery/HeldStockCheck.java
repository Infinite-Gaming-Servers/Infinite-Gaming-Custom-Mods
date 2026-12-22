package dev.igs.recovery;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import dev.igs.crates.preview.*;
import net.minecraft.*;
import static dev.igs.crates.preview.StockOfferProbe.*;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.WeightedOpeningGameTest.checkNew;

/** A separate fresh database/world. Observe an actual stock baseline, never issue the projected stack. */
final class HeldStockCheck {
    private HeldStockCheck(){}
    private static final UUID OWNER=SyntheticOwner.OWNER,ATTEMPT=new UUID(0x5345414dL,1),LEASE=new UUID(0x5345414dL,2);
    private static final OfferJournal.Identity EXPECTED=new OfferJournal.Identity("garden","normal");
    private static final WeightedPolicy.Draw NEVER=()->{throw new AssertionError("Unexpected redraw");};
    private static String idOf(class_1799 s){return class_7923.field_41178.method_10221(s.method_7909()).toString();}
    record Read(Quote q,OfferJournal.HeldSnapshot history){}
    static class Case {
        final WeightedOpeningGameTest.Fixture f;final ConfiguredOffer.QuoteBasis offer,changed,otherKey;
        final NativeMixedWitness.Image image;final Quote draft;final class_7225.class_7874 registry;
        final class_1799 diamond=new class_1799(class_1802.field_8477,4);
        Case(WeightedOpeningGameTest.Fixture f,boolean restart)throws Exception{
            this.f=f;registry=f.s.method_30611();
            var copy=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"native-stock-copy-").toRealPath();
            var files=Files.createDirectory(copy.resolve("crates"));var keys=Files.createDirectory(copy.resolve("keys"));
            Files.writeString(copy.resolve("config.yml"),CopiedCatalogueCheck.SETTINGS);
            Files.writeString(keys.resolve("normal.yml"),"Name: Normal Key\nVirtual: true\n");
            Files.writeString(keys.resolve("other.yml"),"Name: Normal Key\nVirtual: true\n");
            var path=files.resolve("garden.yml");
            String yaml=CopiedCatalogueCheck.HEAD+CopiedCatalogueCheck.row("gem","rare",1,"diamond",4)+CopiedCatalogueCheck.row("leaf","common",3,"emerald",2);
            Files.writeString(path,yaml.replace("Key: normal","Key: other"));otherKey=ConfiguredOffer.read(copy,"garden",registry).orElseThrow();
            Files.writeString(path,yaml.replace("diamond\",count:4","diamond\",count:5"));changed=ConfiguredOffer.read(copy,"garden",registry).orElseThrow();
            Files.writeString(path,yaml);offer=ConfiguredOffer.read(copy,"garden",registry).orElseThrow();
            if(restart){
                if(f.s.method_3760().method_14600(f.p).isEmpty())throw new AssertionError("No canonical saved synthetic owner to load");
            }else{
                if(Files.exists(NativeMixedWitness.primary(f.s)))throw new AssertionError("Requires a new stock fixture");
                f.p.method_31548().method_5447(ITEM_SLOT,new class_1799(class_1802.field_8620,8));
                f.p.method_31548().method_5447(KEY_SLOT,NativeMixedWitness.nativeKey(OWNER,WeightedOpeningGameTest.SERIAL));
                if(!SyntheticOwner.baseline(f.s,f.p))throw new AssertionError("Missing actual stock baseline save");
            }
            image=NativeMixedWitness.baseline(f.s,true);var memory=StockCustody.memory(f.s,f.p);
            if(!image.inventory().equals(memory.inventory())||!OWNER.equals(image.doc().method_25926("UUID")))throw new AssertionError("Stock reload and native memory disagree");
            draft=new Quote(OWNER,ATTEMPT,LEASE,Mode.FREE_VIRTUAL,1,null,null,2,0,image.hash(),NativeMixedWitness.others(image,Mode.FREE_VIRTUAL,2),null);
        }
        Read read(boolean first)throws Exception{
            if(first){
                try(var c=f.recorder.getConnection()){c.setAutoCommit(false);
                    checkNew("HS21 server cannot draw or record an offer before any canonical native prestate is bound",
                        OfferJournal.selectHeld(c,OWNER,ATTEMPT,EXPECTED,offer,null).isEmpty());
                    c.rollback();
                }
                WeightedOpeningGameTest.seed(f.issuer,f.admin);
                try(var c=f.authority.getConnection();var x=c.prepareStatement("INSERT INTO "+AUTH+"weight_catalog VALUES(1,UNHEX(?))");var y=c.prepareStatement("INSERT INTO "+AUTH+"weight_identity VALUES(?,'-')")){
                    x.setString(1,offer.digest());y.setBytes(1,id(OWNER));x.executeUpdate();y.executeUpdate();
                }
            }
            var q=f.engine.planCopied(draft,EXPECTED,first?offer:null,first?()->.05:NEVER).orElseThrow();
            var history=f.engine.inspectHeld(draft,EXPECTED).orElseThrow();
            return new Read(q,history);
        }
        OfferJournal.StockBasis stock(int slot,String base,String rest){return new OfferJournal.StockBasis(LEASE,REALM,EPOCH,slot,base,rest);}
        Outcome view(OfferJournal.HeldSnapshot h,ConfiguredOffer.QuoteBasis cfg,PriceKind mode,UUID owner,UUID attempt,OfferJournal.StockBasis stamp,Map<Integer,class_2487> slots,String chosen,class_1799 item){
            return StockOfferProbe.inspect(h,cfg,mode,owner,attempt,stamp,slots,chosen,item,registry);
        }
        Outcome ordinary(OfferJournal.HeldSnapshot h){return view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stock(2,image.hash(),draft.other()),image.inventory(),"gem",diamond);}
        void initial(Read read)throws Exception{
            var h=read.history();var q=read.q();var slots=image.inventory();var stamp=h.stock();
            checkNew("HS01 newly committed price and native basis pin the same actual realm, epoch, attempt, lease, slot, compressed stock bytes and companion slots",
                h.owner().equals(OWNER)&&h.attempt().equals(ATTEMPT)&&stamp.equals(stock(2,image.hash(),draft.other()))&&h.terms().identity().equals(EXPECTED)&&NativeMixedWitness.before(image,q));
            var good=ordinary(h);
            checkNew("HS02 exactly one virtual-key price and selected four diamonds give only a held detached projection",good.state()==State.MATCH_HELD_UNSETTLED&&good.item().equals(q.item())&&good.count()==q.reward()&&good.count()==4);
            var delta=new TreeMap<>(slots);var item=new class_2487();item.method_10582("id","minecraft:diamond");item.method_10569("count",4);item.method_10567("Slot",(byte)2);delta.put(2,item);
            checkNew("HS03 native codec forecast differs only by the selected four diamonds in the reserved empty slot",good.projectedInventory().equals(slotDigest(delta,-1,-1))&&!slots.containsKey(2)&&NativeMixedWitness.others(image,Mode.FREE_VIRTUAL,2).equals(stamp.other()));
            checkNew("HS04 matching real iron for the legacy material-cost mode may not pay a named virtual price",f.p.method_31548().method_5438(ITEM_SLOT).method_7947()==8&&view(h,offer,PriceKind.ITEM_COST,OWNER,ATTEMPT,stamp,slots,"gem",diamond).state()==State.PRICE_MISMATCH);
            checkNew("HS05 genuine synthetic issuer serial present in stock cannot substitute for the configured virtual key",idOf(f.p.method_31548().method_5438(KEY_SLOT)).equals("minecraft:trial_key")&&view(h,offer,PriceKind.ISSUED_KEY,OWNER,ATTEMPT,stamp,slots,"gem",diamond).state()==State.PRICE_MISMATCH);
            checkNew("HS06 different key ID with identical key display name refuses native projection",view(h,otherKey,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stamp,slots,"gem",diamond).state()==State.PRICE_MISMATCH);
            checkNew("HS07 revised configured reward quantity refuses old stock observation",view(h,changed,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stamp,slots,"gem",diamond).state()==State.SOURCE_CHANGED);
            checkNew("HS08 a second owner's native scope refuses the original holder",view(h,offer,PriceKind.ONE_VIRTUAL_KEY,new UUID(2,3),ATTEMPT,stamp,slots,"gem",diamond).state()==State.SCOPE_MISMATCH);
            checkNew("HS09 new attempt cannot inherit the same player's previous image/quote",view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,new UUID(2,4),stamp,slots,"gem",diamond).state()==State.SCOPE_MISMATCH);
            var otherLease=new OfferJournal.StockBasis(new UUID(9,8),REALM,EPOCH,2,image.hash(),stamp.other());
            checkNew("HS10 new lease on identical bytes is not an observed predecessor",view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,otherLease,slots,"gem",diamond).state()==State.SCOPE_MISMATCH);
            checkNew("HS11 different canonical generation refuses the forecast",view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stock(2,"1".repeat(64),stamp.other()),slots,"gem",diamond).state()==State.STOCK_CHANGED);
            var changedSide=new TreeMap<>(slots);changedSide.remove(ITEM_SLOT);
            checkNew("HS12 companion slot removal cannot hide under a claimed matching hash",view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stamp,changedSide,"gem",diamond).state()==State.STOCK_CHANGED);
            checkNew("HS13 occupied destination does not overwrite, stack, or seek a different slot",view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stamp,delta,"gem",diamond).state()==State.OCCUPIED);
            checkNew("HS14 different native item and count cannot satisfy the retained reward",view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stamp,slots,"gem",new class_1799(class_1802.field_8687,4)).state()==State.REWARD_MISMATCH&&view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stamp,slots,"gem",new class_1799(class_1802.field_8477,5)).state()==State.REWARD_MISMATCH);
            checkNew("HS15 existing legacy receipt-marked reward is not equal to the configured plain native stack",view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stamp,slots,"gem",NativeMixedWitness.reward(q)).state()==State.REWARD_MISMATCH);
            checkNew("HS16 another visible reward ID is not a fallback for the server's selected row",view(h,offer,PriceKind.ONE_VIRTUAL_KEY,OWNER,ATTEMPT,stamp,slots,"leaf",diamond).state()==State.REWARD_MISMATCH);
            checkNew("HS17 inspecting the forecast leaves the game actor, canonical save, and the real award slot unchanged",NativeMixedWitness.baseline(f.s,false).hash().equals(image.hash())&&slots.equals(StockCustody.memory(f.s,f.p).inventory())&&f.p.method_31548().method_5438(2).method_7960());
            f.onDb(()->{
                var wrong=f.engine.inspectHeld(draft,new OfferJournal.Identity("garden","other"));
                if(wrong.isPresent()||f.engine.reserve(q)!=Result.HOLD)throw new AssertionError("No history or reserve fallback allowed");
                HeldBridgeCheck.review(f.authority,changed.digest());return f.engine.inspectHeld(draft,EXPECTED).orElseThrow();
            },old->{
                checkNew("HS18 withdrawn catalog leaves historical quote intact but no longer qualifies current stock projection",old.terms().equals(h.terms())&&ordinary(old).state()==State.NO_CURRENT_AUTHORITY);
                System.out.println("QA REAL FABRIC HALT AFTER READ-ONLY NATIVE PRICE PROJECTION");System.out.flush();Runtime.getRuntime().halt(85);
            });
        }
        void restart(Read r)throws Exception{
            checkNew("HS19 fresh Fabric and crashed/restarted MariaDB retain the same native binding and old reward, without becoming a write receipt",
                NativeMixedWitness.before(image,r.q())&&r.history().stock().primary().equals(image.hash())&&r.q().pin().name().equals("gem")&&ordinary(r.history()).state()==State.NO_CURRENT_AUTHORITY);
            f.onDb(()->{
                HeldBridgeCheck.review(f.authority,offer.digest());
                if(f.engine.reserve(r.q())!=Result.HOLD)throw new AssertionError("New review cannot unlock old mutation lane");
                return f.engine.inspectHeld(draft,EXPECTED).orElseThrow();
            },again->{checkNew("HS20 re-reviewing exactly the original source only restores a held image projection; same saved inventory still has no payout",
                ordinary(again).state()==State.MATCH_HELD_UNSETTLED&&f.p.method_31548().method_5438(2).method_7960()&&NativeMixedWitness.baseline(f.s,false).hash().equals(image.hash()));
                f.thread.shutdown();f.gt.method_36036();});
        }
    }
    static void run(WeightedOpeningGameTest.Fixture f,boolean restart)throws Exception{
        var test=new Case(f,restart);f.onDb(()->test.read(!restart),r->{if(restart)test.restart(r);else test.initial(r);});
    }
}
