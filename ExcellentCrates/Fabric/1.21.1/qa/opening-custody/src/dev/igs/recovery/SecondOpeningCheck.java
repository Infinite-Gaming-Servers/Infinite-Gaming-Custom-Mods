package dev.igs.recovery;

import java.nio.file.*;
import java.util.*;
import java.sql.*;
import dev.igs.crates.preview.*;
import dev.igs.crates.preview.OpeningSaveJournal.*;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.CopiedSaveCheck.*;
import static dev.igs.recovery.WeightedOpeningGameTest.checkNew;

/** Two ordinary paid source openings, isolated game actor only. Normal login/opening remains off. */
final class SecondOpeningCheck {
    private static final UUID B=new UUID(0x435342L,11),C=new UUID(0x435342L,12),L=new UUID(0x435342L,13);
    private final WeightedOpeningGameTest.Fixture f;private final String phase;private final CopiedSaveCheck helper;
    SecondOpeningCheck(WeightedOpeningGameTest.Fixture f,String phase){this.f=f;this.phase=phase;helper=new CopiedSaveCheck(f,phase);}
    long n(String sql)throws Exception{return helper.value(sql);}
    void ok(int n,String label,boolean pass){checkNew("SG"+String.format(Locale.ROOT,"%02d",n)+" "+label,pass);}
    ItemCurrencyPlan.Scope scope(UUID attempt,UUID owner,String realm,String before,String others){return new ItemCurrencyPlan.Scope(owner,attempt,new OfferJournal.StockBasis(L,realm,EPOCH,4,before,others),0);}
    void go()throws Exception{
        if(f.s.method_3760().method_14600(f.p).isEmpty())throw new AssertionError("Native file did not reload");
        var pair=NativeMixedWitness.paired(f.s,true);var prior=image(pair.old());var now=image(pair.primary());
        if(phase.endsWith("-last")||phase.endsWith("-final2")){finish(prior,now);return;}
        var root=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"chain-source-");
        Files.writeString(root.resolve("config.yml"),CopiedCatalogueCheck.SETTINGS);Files.writeString(Files.createDirectory(root.resolve("keys")).resolve("normal.yml"),"Name: Normal Key\nVirtual: true\n");
        Files.writeString(Files.createDirectory(root.resolve("crates")).resolve("garden.yml"),helper.crate());
        Files.writeString(root.resolve("currencies.yml"),ItemCurrencyCheck.PROVIDER);
        var reg=f.s.method_30611();var basis=ConfiguredOffer.readItemCurrency(root,"garden",reg).orElseThrow();
        var inv=pair.primary().inventory();var others=StockOfferProbe.slotDigest(inv,0,4);
        var src=scope(B,OWNER,REALM,now.bytes(),others);
        var obs=ItemCurrencyPlan.observe(basis,src,inv,reg).orElseThrow();
        var stale=ItemCurrencyPlan.observe(basis,scope(B,OWNER,REALM,prior.bytes(),others),inv,reg).orElseThrow();
        var wrongRealm=ItemCurrencyPlan.observe(basis,scope(B,OWNER,"other-room",now.bytes(),others),inv,reg).orElseThrow();
        var duplicate=ItemCurrencyPlan.observe(basis,scope(A,OWNER,REALM,now.bytes(),others),inv,reg).orElseThrow();
        var sibling=ItemCurrencyPlan.observe(basis,scope(C,OWNER,REALM,now.bytes(),others),inv,reg).orElseThrow();
        f.onDb(()->OpeningSaveJournal.pendingOrHistorical(f.recorder,OWNER,A).orElseThrow(),first->{
            var settled=OpeningSaveJournal.verify(first,prior,now).orElseThrow();
            if(phase.endsWith("-firstcommit")){
                f.onDb(()->{
                    HeldBridgeCheck.review(f.authority,basis.digest());
                    ok(1,"native saved reward plus launcher observation alone does not unlock the next sale",
                        ItemCurrencyPlan.holdNext(f.recorder,obs,settled).isEmpty()&&n("SELECT COUNT(*) FROM weighted_plan")==1&&helper.receipts(0));
                    ok(2,"first independently observed native reward becomes one immutable paired settlement",OpeningSaveJournal.record(f.recorder,settled)==Finish.RECORDED&&helper.receipts(1));
                    if(phase.contains("-repeat-")){
                        var pre=ItemCurrencyPlan.holdNext(f.recorder,obs,settled).orElseThrow();
                        checkNew("RG01 source cap two admits a second quote in the same live window, without spending or recording twice",
                            pre.before()==6&&basis.cap()==2&&basis.period()==120&&helper.receipts(1)&&n("SELECT COUNT(*) FROM copied_open_hold")==1);
                    }else ok(3,"fresh receipt does not skip the conservative source cooldown",ItemCurrencyPlan.holdNext(f.recorder,obs,settled).isEmpty()&&n("SELECT COUNT(*) FROM copied_open_lineage")==0);
                    return true;
                },unused->halt(88,"AFTER BOTH RECEIPTS"));return;
            }
            f.onDb(()->{
                ok(4,"old native primary cannot be used for a new price quote",ItemCurrencyPlan.holdNext(f.recorder,stale,settled).isEmpty());
                ok(5,"a different realm cannot consume another realm's receipt",ItemCurrencyPlan.holdNext(f.recorder,wrongRealm,settled).isEmpty());
                ok(6,"next sale cannot reuse the previous purchase ID",ItemCurrencyPlan.holdNext(f.recorder,duplicate,settled).isEmpty());
                ok(7,"a reviewed quote without the native transition cannot start the next sale",ItemCurrencyPlan.holdNext(f.recorder,obs,null).isEmpty());
                HeldBridgeCheck.review(f.authority,"4".repeat(64));
                ok(8,"withdrawn source review stops next quote despite historic payment",ItemCurrencyPlan.holdNext(f.recorder,obs,settled).isEmpty());
                HeldBridgeCheck.review(f.authority,basis.digest());
                var frozen=ItemCurrencyPlan.holdNext(f.recorder,obs,settled).orElseThrow();
                ok(9,"next price based on the remaining units, not original eight; independent reward binding",frozen.before()==8-helper.cost()&&frozen.price().amount()==helper.cost()&&!frozen.binding().equals(first.binding()));
                ok(10,"reopening same quote is stable and competing successor cannot branch the owner history",ItemCurrencyPlan.holdNext(f.recorder,obs,settled).orElseThrow().equals(frozen)
                    &&ItemCurrencyPlan.holdNext(f.recorder,sibling,settled).isEmpty()&&n("SELECT COUNT(*) FROM copied_open_lineage")==1);
                return ItemCurrencyPlan.history(f.recorder,src).orElseThrow();
            },held->{
                var firstShape=OpeningSaveJournal.item(held,obs).orElseThrow();var child=OpeningSaveJournal.itemNext(held,obs,settled).orElseThrow();
                ok(11,"saved parent tag must remain; unrelated historic attempt cannot substitute",OpeningSaveJournal.isPredecessor(child,now)&&!OpeningSaveJournal.isPredecessor(child,new Image(OWNER,now.bytes(),now.slots(),Set.of("fixture_untouched")))
                    &&!OpeningSaveJournal.isPredecessor(child,new Image(OWNER,now.bytes(),now.slots(),Set.of("igs.copied_open."+"f".repeat(64)))));
                f.onDb(()->{
                    ok(12,"new sale has no payment authority merely because the previous sale was paid",OpeningSaveJournal.reserve(f.recorder,child).state()==Reserve.HOLD);
                    try(var c=f.authority.getConnection();var t=c.prepareStatement("INSERT INTO "+AUTH+"copied_open_request VALUES(?,?,UNHEX(?))")){
                        t.setBytes(1,id(B));t.setBytes(2,id(OWNER));t.setString(3,child.binding());t.executeUpdate();}
                    ok(13,"second-generation quote cannot reserve through first-generation API even with fresh approval",OpeningSaveJournal.reserve(f.recorder,firstShape).state()==Reserve.HOLD);
                    var r=OpeningSaveJournal.reserve(f.recorder,child);
                    ok(14,"separate paid intent yields one ticket, and readback cannot issue a second",r.state()==Reserve.FIRST&&OpeningSaveJournal.reserve(f.recorder,child).first().isEmpty()
                       &&OpeningSaveJournal.reserve(f.recorder,first).first().isEmpty()&&n("SELECT COUNT(*) FROM copied_open_hold")==2&&helper.receipts(1));
                    return r.first().orElseThrow();
                },ticket->{
                    var q=new Quote(OWNER,B,L,MixedCustodyProof.Mode.ITEM_COST,2,A,null,4,8-helper.cost(),now.bytes(),others,null);
                    var freeze=MixedFreeze.hold(f.s,f.p,q,false);
                    ok(15,"stock applies the second real cost once and preserves the first reward in its original slot",MixedFreeze.stageCopied(freeze,child,ticket)
                        &&f.p.method_31548().method_5438(0).method_7947()==8-2*helper.cost()&&f.p.method_31548().method_5438(2).method_7947()==4&&f.p.method_31548().method_5438(4).method_7947()==4);
                    if(!SyntheticOwner.mutation(freeze))throw new AssertionError("Second native save not reached");
                    var pair2=NativeMixedWitness.paired(f.s,true);var backup=image(pair2.old());var post=image(pair2.primary());
                    ok(16,"second stock rotation makes first paid canonical file the exact new backup and retains both attempt tags",backup.equals(now)
                        &&post.tags().equals(Set.of("fixture_untouched",first.witnessTag(),child.witnessTag()))&&OpeningSaveJournal.verify(child,backup,post).isPresent());
                    f.onDb(()->{
                        ok(17,"prior independently observed receipt cannot attest the new canonical save",OpeningSaveJournal.record(f.recorder,OpeningSaveJournal.verify(child,backup,post).orElseThrow())==Finish.HOLD&&helper.receipts(1));
                        return true;
                    },unused->halt(87,"AFTER NATIVE SAVE BEFORE DATABASE OBSERVATION"));
                });
            });
        });
    }
    void finish(Image prior,Image now)throws Exception{
        boolean last=phase.endsWith("-final2");boolean stock=f.p.method_31548().method_5438(0).method_7947()==8-2*helper.cost()&&f.p.method_31548().method_5438(2).method_7947()==4&&f.p.method_31548().method_5438(4).method_7947()==4;
        f.onDb(()->{
            var first=OpeningSaveJournal.pendingOrHistorical(f.recorder,OWNER,A).orElseThrow();var child=OpeningSaveJournal.pendingOrHistorical(f.recorder,OWNER,B).orElseThrow();
            var witness=OpeningSaveJournal.verify(child,prior,now).orElseThrow();
            if(!last)ok(18,"second independently observed save commits a second receipt pair, not a second grant",OpeningSaveJournal.record(f.recorder,witness)==Finish.RECORDED&&helper.receipts(2)&&stock);
            else ok(19,"fresh game and database keep both paid rewards, two remaining ingots, both receipt pairs, two unused virtual keys",
                stock&&helper.balance()==2&&helper.receipts(2)&&OpeningSaveJournal.record(f.recorder,witness)==Finish.HISTORICAL_ONLY
                &&OpeningSaveJournal.reserve(f.recorder,first).first().isEmpty()&&OpeningSaveJournal.reserve(f.recorder,child).first().isEmpty());
            return true;
        },ignored->{if(last)helper.finish();else halt(88,"AFTER BOTH RECEIPTS");});
    }
}
