package dev.igs.recovery;

import dev.igs.crates.preview.*;
import dev.igs.crates.preview.OpeningSaveJournal.*;
import java.nio.file.*;
import java.util.*;
import static dev.igs.recovery.CopiedSaveCheck.*;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.WeightedOpeningGameTest.checkNew;

/** Exercise a third independent source-priced purchase, not an authenticated opening command. */
final class RepeatingOpeningCheck {
    private static final UUID B=new UUID(0x435342L,11),C=new UUID(0x435342L,21),D=new UUID(0x435342L,22),L=new UUID(0x435342L,23);
    private final WeightedOpeningGameTest.Fixture f;private final String phase;private final CopiedSaveCheck h;
    RepeatingOpeningCheck(WeightedOpeningGameTest.Fixture f,String phase){this.f=f;this.phase=phase;h=new CopiedSaveCheck(f,phase);}
    private void ok(int n,String label,boolean b){checkNew("RG"+String.format(Locale.ROOT,"%02d",n)+" "+label,b);}
    private int count(int slot){return f.p.method_31548().method_5438(slot).method_7947();}
    private boolean plain(int slot,String name,int n){return count(slot)==n&&itemId(f.p.method_31548().method_5438(slot)).equals(name);}
    private record Plans(Plan one,Plan two,Plan three){}
    private ItemCurrencyPlan.Scope scope(UUID a,NativeMixedWitness.Image i,int slot){
        return new ItemCurrencyPlan.Scope(OWNER,a,new OfferJournal.StockBasis(L,REALM,EPOCH,slot,i.hash(),StockOfferProbe.slotDigest(i.inventory(),0,slot)),0);}
    void go()throws Exception{
        if(f.s.method_3760().method_14600(f.p).isEmpty())throw new AssertionError("Missing actual native reload");
        var pair=NativeMixedWitness.paired(f.s,true);
        var root=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"repeating-source-");
        Files.writeString(root.resolve("config.yml"),CopiedCatalogueCheck.SETTINGS);
        Files.writeString(Files.createDirectory(root.resolve("keys")).resolve("normal.yml"),"Name: Normal Key\nVirtual: true\n");
        Files.writeString(Files.createDirectory(root.resolve("crates")).resolve("garden.yml"),h.crate());
        Files.writeString(root.resolve("currencies.yml"),ItemCurrencyCheck.PROVIDER);
        var basis=ConfiguredOffer.readItemCurrency(root,"garden",f.s.method_30611()).orElseThrow();
        f.onDb(()->new Plans(OpeningSaveJournal.pendingOrHistorical(f.recorder,OWNER,A).orElseThrow(),
            OpeningSaveJournal.pendingOrHistorical(f.recorder,OWNER,B).orElseThrow(),OpeningSaveJournal.pendingOrHistorical(f.recorder,OWNER,C).orElse(null)),p->{
            var prior=image(pair.old());var current=image(pair.primary());
            if(phase.endsWith("-thirdrecord")||phase.endsWith("-thirdend")){end(basis,p,prior,current);return;}
            var second=OpeningSaveJournal.verify(p.two(),prior,current).orElseThrow();var sc=scope(C,pair.primary(),5);
            var obs=ItemCurrencyPlan.observe(basis,sc,pair.primary().inventory(),f.s.method_30611()).orElseThrow();
            var sibling=ItemCurrencyPlan.observe(basis,scope(D,pair.primary(),5),pair.primary().inventory(),f.s.method_30611()).orElseThrow();
            if(phase.endsWith("-thirdcap")){
                f.onDb(()->{
                    ok(2,"unreceipted second purchase cannot serve as third parent",ItemCurrencyPlan.holdNext(f.recorder,obs,second).isEmpty()&&h.receipts(1));
                    if(OpeningSaveJournal.record(f.recorder,second)!=Finish.RECORDED)throw new AssertionError("Second receipt failed");
                    ok(3,"two distinct settled payments fill a cap-two live window; no third quote or intent is created",ItemCurrencyPlan.holdNext(f.recorder,obs,second).isEmpty()
                            &&h.receipts(2)&&h.value("SELECT COUNT(*) FROM weighted_plan")==2&&h.value("SELECT COUNT(*) FROM copied_open_hold")==2);
                    return true;
                },u->halt(88,"AFTER BOTH RECEIPTS"));return;
            }
            if(phase.endsWith("-thirdquote")){
                f.onDb(()->{
                    var third=ItemCurrencyPlan.holdNext(f.recorder,obs,second).orElseThrow();
                    ok(4,"after a real window expires, third offer uses remaining four iron, fresh attempt and reviewed source with two reward IDs",
                        basis.options().size()==2&&third.before()==4&&third.price().amount()==2&&!Set.of(p.one().binding(),p.two().binding()).contains(third.binding())
                        &&h.receipts(2)&&h.value("SELECT COUNT(*) FROM copied_open_hold")==2);
                    ok(5,"no competing branch from a settled second parent and exact historical third choice remains fixed",
                        ItemCurrencyPlan.holdNext(f.recorder,sibling,second).isEmpty()&&ItemCurrencyPlan.holdNext(f.recorder,obs,second).orElseThrow().equals(third));
                    ok(6,"first and second prior receipt histories cannot yield another ticket when a third quote exists",OpeningSaveJournal.reserve(f.recorder,p.one()).first().isEmpty()
                        &&OpeningSaveJournal.reserve(f.recorder,p.two()).first().isEmpty()&&h.value("SELECT COUNT(*) FROM copied_open_lineage")==2);return true;
                },u->h.finish());return;
            }
            f.onDb(()->ItemCurrencyPlan.history(f.recorder,sc).orElseThrow(),held->{
                var third=OpeningSaveJournal.itemNext(held,obs,second).orElseThrow();
                var originalTags=current.tags();var incomplete=new HashSet<>(originalTags);incomplete.remove(p.one().witnessTag());
                ok(7,"exact third predecessor requires both older purchase tags, not only the latest",third.generation()==3&&OpeningSaveJournal.isPredecessor(third,current)
                    &&!OpeningSaveJournal.isPredecessor(third,new Image(OWNER,current.bytes(),current.slots(),incomplete)));
                var full=new HashSet<>(originalTags);for(int i=full.size();i<1024;i++)full.add("full_fixture_"+i);
                ok(8,"full native tag storage cannot be accepted as a payable predecessor",full.size()==1024&&!OpeningSaveJournal.isPredecessor(third,new Image(OWNER,current.bytes(),current.slots(),full)));
                f.onDb(()->{
                    ok(9,"third planned choice recovered after a database and game restart still requires its own approval",
                        OpeningSaveJournal.reserve(f.recorder,third).state()==Reserve.HOLD&&h.value("SELECT COUNT(*) FROM copied_open_hold")==2);
                    try(var c=f.authority.getConnection();var t=c.prepareStatement("INSERT INTO "+AUTH+"copied_open_request VALUES(?,?,UNHEX(?))")){
                        t.setBytes(1,id(C));t.setBytes(2,id(OWNER));t.setString(3,third.binding());t.executeUpdate();}
                    var r=OpeningSaveJournal.reserve(f.recorder,third);
                    ok(10,"third reservation is replay-resistant and attaches to generation two, not generation one",
                        r.first().isPresent()&&OpeningSaveJournal.reserve(f.recorder,third).first().isEmpty()
                        &&h.value("SELECT COUNT(*) FROM copied_open_lineage x JOIN weighted_plan a ON a.attempt=x.parent_id WHERE x.depth=3 AND a.generation=2")==1);return r.first().orElseThrow();
                },t->{
                    var quote=new Quote(OWNER,C,L,MixedCustodyProof.Mode.ITEM_COST,3,B,null,5,4,current.bytes(),sc.stock().other(),null);
                    var freeze=MixedFreeze.hold(f.s,f.p,quote,false);
                    ok(11,"third actual debit leaves two iron and all three separate four-diamond rewards, no duplicate stock application",
                        MixedFreeze.stageCopied(freeze,third,t)&&!MixedFreeze.stageCopied(freeze,third,t)&&plain(0,"minecraft:iron_ingot",2)
                        &&plain(2,"minecraft:diamond",4)&&plain(4,"minecraft:diamond",4)&&plain(5,"minecraft:diamond",4));
                    if(!SyntheticOwner.mutation(freeze))throw new AssertionError("Third native save missing");
                    var ends=NativeMixedWitness.paired(f.s,true);var back=image(ends.old());var after=image(ends.primary());
                    var latest=OpeningSaveJournal.verify(third,back,after).orElseThrow();
                    ok(12,"both historical tags survive third native save; backup is exactly second paid image",back.equals(current)
                            &&after.tags().equals(Set.of("fixture_untouched",p.one().witnessTag(),p.two().witnessTag(),third.witnessTag()))&&latest.samePaidSave(after));
                    f.onDb(()->{ok(13,"third receipt cannot borrow either earlier independent file observation",OpeningSaveJournal.record(f.recorder,latest)==Finish.HOLD&&h.receipts(2));return true;},
                        u->halt(87,"AFTER NATIVE SAVE BEFORE DATABASE OBSERVATION"));
                });
            });
        });
    }
    private void end(ConfiguredOffer.QuoteBasis basis,Plans p,Image prior,Image current)throws Exception{
        var w=OpeningSaveJournal.verify(p.three(),prior,current).orElseThrow();boolean terminal=phase.endsWith("-thirdend");
        boolean stock=plain(0,"minecraft:iron_ingot",2)&&plain(2,"minecraft:diamond",4)&&plain(4,"minecraft:diamond",4)&&plain(5,"minecraft:diamond",4);
        f.onDb(()->{
            if(!terminal)ok(14,"third separately observed save commits both receipts without changing the other two purchases",stock&&OpeningSaveJournal.record(f.recorder,w)==Finish.RECORDED&&h.receipts(3));
            else ok(15,"fresh database and game preserve all three receipts and original key balance; no historical ticket is issued",stock&&h.receipts(3)&&h.balance()==2
                &&OpeningSaveJournal.record(f.recorder,w)==Finish.HISTORICAL_ONLY&&OpeningSaveJournal.reserve(f.recorder,p.three()).first().isEmpty());
            return true;
        },u->{
            if(!terminal){halt(88,"AFTER BOTH RECEIPTS");return;}
            if(!f.p.method_5780("ordinary_progress_marker")||!SyntheticOwner.baseline(f.s,f.p))throw new AssertionError("Expected ordinary native save");
            var next=NativeMixedWitness.paired(f.s,true);var nextImage=image(next.primary());
            ok(16,"ordinary post-opening save with unchanged inventory is not the exact witnessed predecessor",image(next.old()).equals(current)
                &&nextImage.slots().equals(current.slots())&&!nextImage.bytes().equals(current.bytes())&&!w.samePaidSave(nextImage));
            var sc=scope(D,next.primary(),6);var obs=ItemCurrencyPlan.observe(basis,sc,next.primary().inventory(),f.s.method_30611()).orElseThrow();
            f.onDb(()->{ok(17,"intervening native write refuses fourth offer instead of guessing continuity or changing inventory or ledger",
                ItemCurrencyPlan.holdNext(f.recorder,obs,w).isEmpty()&&h.receipts(3)&&h.value("SELECT COUNT(*) FROM weighted_plan")==3&&h.value("SELECT COUNT(*) FROM copied_open_hold")==3);
                return true;},ignored->h.finish());
        });
    }
}
