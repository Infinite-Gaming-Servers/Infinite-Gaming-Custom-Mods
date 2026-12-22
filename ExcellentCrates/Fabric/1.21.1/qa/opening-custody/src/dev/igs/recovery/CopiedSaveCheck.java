package dev.igs.recovery;

import dev.igs.crates.preview.*;
import dev.igs.crates.preview.OpeningSaveJournal.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import net.minecraft.*;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.WeightedOpeningGameTest.checkNew;

/** Isolated native actor and independent SQL-role rehearsal; no signed-in route or real player. */
final class CopiedSaveCheck {
    static final UUID OWNER=SyntheticOwner.OWNER,A=new UUID(0x435342L,1),LEASE=new UUID(0x435342L,2);
    static final String R="copied_open_receipt";
    final WeightedOpeningGameTest.Fixture f;final boolean item,beforeStop;final String phase;
    CopiedSaveCheck(WeightedOpeningGameTest.Fixture f,String phase){this.f=f;this.phase=phase;item=phase.contains("-item-");beforeStop=phase.contains("-nosave-");}
    static Image image(NativeMixedWitness.Image i){
        var doc=i.doc();var tags=new HashSet<String>();
        if(doc.method_10545("Tags")){
            var list=doc.method_10554("Tags",8);if(!list.equals(doc.method_10580("Tags")))throw new AssertionError("Invalid native tag list");
            for(int x=0;x<list.size();x++)if(!tags.add(list.method_10608(x)))throw new AssertionError("Duplicate native tag");
        }
        return new Image(doc.method_25926("UUID"),i.hash(),StockOfferProbe.slotDigest(i.inventory(),-1,-1),tags);
    }
    boolean gold(){return phase.contains("-gold-");}
    int cost(){return phase.contains("-exact-")?8:phase.contains("-repeat-")?2:3;}
    String crate(){
        var src=ItemCurrencyCheck.CRATE.replace("3.0",cost()+".0");
        if(phase.contains("-repeat-"))return src.replace("Value: 45","Value: 120").replace("Amount: 9","Amount: 2")+CopiedCatalogueCheck.row("another","rare",1,"diamond",4);
        return phase.contains("-chain-")?src.replace("Value: 45","Value: 5").replace("Amount: 9","Amount: 1"):src;
    }
    String unit(){return gold()?"minecraft:gold_ingot":"minecraft:iron_ingot";}
    static class_1799 nativeUnit(String id,int count,class_7225.class_7874 reg){
        var n=new class_2487();n.method_10582("id",id);n.method_10569("count",count);
        return class_1799.method_57360(reg,n).orElseThrow();
    }
    static String itemId(class_1799 stack){return class_7923.field_41178.method_10221(stack.method_7909()).toString();}
    void editChecks(Plan plan,Image before,Map<Integer,class_2487> memory,class_7225.class_7874 reg){
        var edit=NativeOpeningEdit.prepare(plan,before,memory,before.tags(),reg).orElseThrow();
        var change=edit.remainder().orElseThrow();
        checkNew("ED01 non-iron currency uses the reviewed provider and the exact debit and output slots",
                plan.material().equals(unit())&&plan.take()==cost()&&edit.debitSlot()==0&&edit.awardSlot()==2);
        if(cost()<8){
            checkNew("ED02 partial payment returns configured gold rather than the former hard-coded iron",
                    itemId(change).equals(unit())&&change.method_7947()==8-cost());
            change.method_7939(1);
            checkNew("ED03 mutating a preview remainder cannot alter the next handoff",edit.remainder().orElseThrow().method_7947()==8-cost());
        }else checkNew("ED11 exact payment represents slot removal, not a zero-count currency replacement",change.method_7960());
        edit.reward().method_7939(1);
        checkNew("ED04 preview reward has no mutable alias to the prepared reward",edit.reward().method_7947()==4&&itemId(edit.reward()).equals("minecraft:diamond"));
        var occupied=new TreeMap<>(memory);occupied.put(2,memory.get(3));
        checkNew("ED05 newly occupied reward slot cannot be overwritten",NativeOpeningEdit.prepare(plan,before,occupied,before.tags(),reg).isEmpty());
        var swapped=new TreeMap<>(memory);var debit=memory.get(0).method_10553();debit.method_10582("id","minecraft:iron_ingot");swapped.put(0,debit);
        checkNew("ED06 same count of old iron is not valid current gold stock",NativeOpeningEdit.prepare(plan,before,swapped,before.tags(),reg).isEmpty());
        swapped=new TreeMap<>(memory);swapped.remove(3);
        checkNew("ED07 movement of unrelated issued key invalidates the detached preview",NativeOpeningEdit.prepare(plan,before,swapped,before.tags(),reg).isEmpty());
        var wrongSlot=new TreeMap<>(memory);debit=memory.get(0).method_10553();debit.method_10567("Slot",(byte)1);wrongSlot.put(0,debit);
        checkNew("ED08 slot map and slot encoded in native data must agree",NativeOpeningEdit.prepare(plan,before,wrongSlot,before.tags(),reg).isEmpty());
        checkNew("ED09 unrelated current player tags must still agree before handoff",NativeOpeningEdit.prepare(plan,before,memory,Set.of(),reg).isEmpty());
        checkNew("ED10 repeated preparation did not spend inventory, add the tag, or grant a reward",StockOfferProbe.slotDigest(memory,-1,-1).equals(before.slots())
                &&!f.p.method_5752().contains(plan.witnessTag())&&f.p.method_31548().method_5438(2).method_7960()&&f.p.method_31548().method_5438(0).method_7947()==8);
    }
    void test(String n,String text,boolean ok){checkNew((item?"OI":"OV")+n+" "+text,ok);}
    long value(String sql)throws Exception{try(var c=f.admin.getConnection();var t=c.createStatement();var r=t.executeQuery(sql)){r.next();return r.getLong(1);}}
    long balance()throws Exception{return value("SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance");}
    static void admin(DataSource ds,String sql)throws SQLException{try(var c=ds.getConnection();var t=c.createStatement()){t.execute(sql);}}
    void approvals(Plan plan,boolean post,String after)throws SQLException{
        String sql=post?"INSERT INTO "+AUTH+"copied_open_observed VALUES(?,?,UNHEX(?),UNHEX(?),UNHEX(?))":"INSERT INTO "+AUTH+"copied_open_request VALUES(?,?,UNHEX(?))";
        try(var c=f.authority.getConnection();var t=c.prepareStatement(sql)){
            t.setBytes(1,id(A));t.setBytes(2,id(OWNER));t.setString(3,plan.binding());if(post){t.setString(4,plan.prior());t.setString(5,after);}t.executeUpdate();}
    }
    boolean receipts(int n)throws Exception{return value("SELECT COUNT(*) FROM "+R)==n&&value("SELECT COUNT(*) FROM "+AUTH+R)==n;}
    record Offer(ItemCurrencyPlan.Reading paid,OfferJournal.HeldSnapshot key){}
    void begin()throws Exception{
        var dir=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"opening-source-").toRealPath();
        Files.writeString(dir.resolve("config.yml"),CopiedCatalogueCheck.SETTINGS);
        Files.writeString(Files.createDirectory(dir.resolve("keys")).resolve("normal.yml"),"Name: Normal Key\nVirtual: true\n");
        Files.writeString(Files.createDirectory(dir.resolve("crates")).resolve("garden.yml"),item?crate():CopiedCatalogueCheck.HEAD+CopiedCatalogueCheck.row("gem","rare",1,"diamond",4));
        Files.writeString(dir.resolve("currencies.yml"),ItemCurrencyCheck.PROVIDER.replace("minecraft:iron_ingot",unit()));
        var reg=f.s.method_30611();var offer=(item?ConfiguredOffer.readItemCurrency(dir,"garden",reg):ConfiguredOffer.read(dir,"garden",reg)).orElseThrow();
        if(Files.exists(NativeMixedWitness.primary(f.s)))throw new AssertionError("Requires fresh world");
        f.p.method_31548().method_5447(0,nativeUnit(unit(),8,reg));f.p.method_31548().method_5447(3,NativeMixedWitness.nativeKey(OWNER,WeightedOpeningGameTest.SERIAL));
        if(!f.p.method_5780("fixture_untouched")||!SyntheticOwner.baseline(f.s,f.p))throw new AssertionError("Missing stock predecessor");
        var original=NativeMixedWitness.baseline(f.s,true);var map=original.inventory();
        var mode=item?MixedCustodyProof.Mode.ITEM_COST:MixedCustodyProof.Mode.FREE_VIRTUAL;
        var stamp=new OfferJournal.StockBasis(LEASE,REALM,EPOCH,2,original.hash(),NativeMixedWitness.others(original,mode,2));
        var draft=new Quote(OWNER,A,LEASE,mode,1,null,null,2,item?8:0,stamp.primary(),stamp.other(),null);
        var keyId=new OfferJournal.Identity("garden","normal");
        var prediction=item?ItemCurrencyPlan.observe(offer,new ItemCurrencyPlan.Scope(OWNER,A,stamp,0),map,reg).orElseThrow():null;
        f.onDb(()->{
            WeightedOpeningGameTest.seed(f.issuer,f.admin);
            if(!item)admin(f.admin,"UPDATE virtual_key_balance SET quantity=1 WHERE key_id='normal'");
            try(var c=f.authority.getConnection();var x=c.prepareStatement("INSERT INTO "+AUTH+"weight_catalog VALUES(1,UNHEX(?))");var y=c.prepareStatement("INSERT INTO "+AUTH+"weight_identity VALUES(?,'-')")){
                x.setString(1,offer.digest());x.executeUpdate();y.setBytes(1,id(OWNER));y.executeUpdate();}
            if(item){ItemCurrencyPlan.hold(f.recorder,prediction).orElseThrow();return new Offer(ItemCurrencyPlan.history(f.recorder,new ItemCurrencyPlan.Scope(OWNER,A,stamp,0)).orElseThrow(),null);}
            f.engine.planCopied(draft,keyId,offer,()->.1).orElseThrow();return new Offer(null,f.engine.inspectHeld(draft,keyId).orElseThrow());
        },held->{
            var plan=(item?OpeningSaveJournal.item(held.paid(),prediction):OpeningSaveJournal.virtual(held.key(),offer,stamp,map,reg)).orElseThrow();
            if(gold())editChecks(plan,image(original),map,reg);
            if(!item){
                var detached=NativeOpeningEdit.prepare(plan,image(original),map,image(original).tags(),reg).orElseThrow();
                checkNew("ED14 virtual-key cost emits no inventory price edit, not an instruction to clear a slot",
                        detached.debitSlot()==-1&&detached.remainder().isEmpty()&&detached.awardSlot()==2&&detached.reward().method_7947()==4);
            }
            test("01","exact source quote and native stock reached common save contract with matching reward",plan.mode().name().equals(item?"ITEM":"VIRTUAL")&&plan.rewardItem().equals("minecraft:diamond")&&plan.rewardCount()==4&&OpeningSaveJournal.isPredecessor(plan,image(original)));
            f.onDb(()->{
                test("02","source approval is not independent intent approval",OpeningSaveJournal.reserve(f.recorder,plan).state()==Reserve.HOLD&&balance()==(item?2:1));
                approvals(plan,false,null);
                admin(f.admin,"ALTER TABLE copied_open_hold ADD CONSTRAINT force_fail CHECK(reward_n<4)");
                boolean failed=false;try{OpeningSaveJournal.reserve(f.recorder,plan);}catch(SQLException e){if(e.getErrorCode()!=4025)throw e;failed=true;}
                test("03","injected intent insert abort leaves the price and journals entirely unchanged",failed&&balance()==(item?2:1)&&value("SELECT COUNT(*) FROM copied_open_hold")==0&&receipts(0));
                admin(f.admin,"ALTER TABLE copied_open_hold DROP CONSTRAINT force_fail");
                var reservation=OpeningSaveJournal.reserve(f.recorder,plan);
                test("04",item?"item reservation never takes virtual or issued keys":"last named virtual key removed only with durable source intent",
                    reservation.state()==Reserve.FIRST&&reservation.first().isPresent()&&balance()==(item?2:0)&&receipts(0));
                var dup=OpeningSaveJournal.reserve(f.recorder,plan);
                test("05","duplicate reserve returns no second native operation",dup.state()==Reserve.EXISTING_NO_REPLAY&&dup.first().isEmpty()&&balance()==(item?2:0));
                HeldBridgeCheck.review(f.authority,"9".repeat(64));return reservation.first().orElseThrow();
            },ticket->{
                if(beforeStop){halt(89,"BEFORE NATIVE SAVE");return;}
                var freeze=MixedFreeze.hold(f.s,f.p,draft,false);
                var pre=image(original);
                var wrong=new Image(pre.owner(),"f".repeat(64),pre.slots(),pre.tags());
                test("22","a missing ticket or different native predecessor cannot authorize or consume the handoff",
                    !MixedFreeze.stageCopied(freeze,plan,null)&&!ticket.takeOnce(plan,wrong)&&f.p.method_31548().method_5438(2).method_7960());
                test("06","actual stock setter changes only approved price slot and reward, exactly once",MixedFreeze.stageCopied(freeze,plan,ticket)&&!MixedFreeze.stageCopied(freeze,plan,ticket)&&!ticket.takeOnce(plan,pre)&&StockOfferProbe.slotDigest(StockCustody.memory(f.s,f.p).inventory(),-1,-1).equals(plan.projected()));
                test("07","vanilla reward retains plain metadata; distinct player tag binds the attempt",f.p.method_31548().method_5438(2).method_57824(class_9334.field_49628)==null&&f.p.method_5752().equals(Set.of("fixture_untouched",plan.witnessTag())));
                if(!SyntheticOwner.mutation(freeze))throw new AssertionError("Unreached stock save");
                var pair=NativeMixedWitness.paired(f.s,true);var prev=image(pair.old());var next=image(pair.primary());
                test("08","actual compressed prior is canonical backup, exact projected stock and new attempt tag became primary",OpeningSaveJournal.verify(plan,prev,next).isPresent()&&f.p.method_31548().method_5438(0).method_7947()==(item?8-cost():8));
                test("09","saved inventory without attempt tag is not a witness",OpeningSaveJournal.verify(plan,prev,new Image(OWNER,next.bytes(),next.slots(),Set.of("fixture_untouched"))).isEmpty());
                test("10","attempt tag on stale inventory is not a witness",OpeningSaveJournal.verify(plan,prev,new Image(OWNER,next.bytes(),prev.slots(),next.tags())).isEmpty());
                test("11","inverted backup/primary and foreign owner fail separately",OpeningSaveJournal.verify(plan,next,prev).isEmpty()&&OpeningSaveJournal.verify(plan,prev,new Image(new UUID(3,7),next.bytes(),next.slots(),next.tags())).isEmpty());
                var first=OpeningSaveJournal.verify(plan,prev,next).orElseThrow();
                f.onDb(()->{
                    test("12","game cannot record even an exact save before the independent witness sees canonical files",OpeningSaveJournal.record(f.recorder,first)==Finish.HOLD&&receipts(0));
                    boolean refused=false;try{approvals(plan,true,first.after());}catch(SQLException e){if(e.getErrorCode()!=1142)throw e;refused=true;}
                    test("23","game-side approval identity cannot supply the separate launcher stock-witness row",refused&&System.getenv("stock_secret")==null&&value("SELECT COUNT(*) FROM "+AUTH+"copied_open_observed")==0);
                    return true;
                },unused->halt(87,"AFTER NATIVE SAVE BEFORE DATABASE OBSERVATION"));
            });
        });
    }
    static void halt(int n,String msg){System.out.println("QA COPIED OPEN "+msg);System.out.flush();Runtime.getRuntime().halt(n);}
    void recover()throws Exception{
        if(f.s.method_3760().method_14600(f.p).isEmpty())throw new AssertionError("Missing canonical reload");
        f.onDb(()->OpeningSaveJournal.pendingOrHistorical(f.recorder,OWNER,A).orElseThrow(),plan->{
            if(beforeStop){
                var original=NativeMixedWitness.baseline(f.s,true);
                test("20","restart after reservation but before save retains original stock and no attempt tag",OpeningSaveJournal.isPredecessor(plan,image(original))&&f.p.method_31548().method_5438(2).method_7960()&&f.p.method_31548().method_5438(0).method_7947()==8);
                f.onDb(()->{
                    var replay=OpeningSaveJournal.reserve(f.recorder,plan);
                    test("21","indeterminate pre-save intent cannot replay, award, refund, or fabricate receipts",replay.state()==Reserve.EXISTING_NO_REPLAY&&replay.first().isEmpty()&&OpeningSaveJournal.record(f.recorder,null)==Finish.HOLD&&balance()==(item?2:0)&&receipts(0));return true;
                },ok->finish());return;
            }
            var pair=NativeMixedWitness.paired(f.s,true);var prev=image(pair.old());var next=image(pair.primary());
            var witness=OpeningSaveJournal.verify(plan,prev,next).orElseThrow();
            boolean last=phase.endsWith("-final");
            if(last&&gold()){var currency=f.p.method_31548().method_5438(0);
                checkNew(cost()==8?"ED13 full gold payment stays empty after both restarts":"ED12 partial gold payment remains five genuine gold ingots after both restarts",
                    (cost()==8?currency.method_7960():itemId(currency).equals(unit())&&currency.method_7947()==5)
                    &&plan.material().equals(unit())&&plan.take()==cost()&&plan.before()==8);}
            if(last)test("18","second game restart loads a single plain reward, correct material cost, intact issued key and original attempt tag",f.p.method_31548().method_5438(0).method_7947()==(item?8-cost():8)&&f.p.method_31548().method_5438(2).method_7947()==4&&!f.p.method_31548().method_5438(3).method_7960()&&f.p.method_5752().contains(plan.witnessTag()));
            f.onDb(()->{
                if(last){test("19","successful commit survives process/database crash and returns historical only without extra charge",OpeningSaveJournal.record(f.recorder,witness)==Finish.HISTORICAL_ONLY&&balance()==(item?2:0)&&receipts(1));return true;}
                if(value("SELECT COUNT(*) FROM "+AUTH+"copied_open_observed")!=1||!receipts(0))throw new AssertionError("Independent stock-file witness missing after restart");
                admin(f.admin,"UPDATE "+AUTH+"gate_epoch SET active=0 WHERE singleton=1");
                test("13","offline epoch authority defers even an exact protected stock observation",OpeningSaveJournal.record(f.recorder,witness)==Finish.HOLD&&receipts(0));
                admin(f.admin,"UPDATE "+AUTH+"gate_epoch SET active=1 WHERE singleton=1");
                admin(f.admin,"ALTER TABLE "+AUTH+R+" ADD CONSTRAINT force_receipt_abort CHECK(after_bytes=prior_bytes)");
                boolean failed=false;try{OpeningSaveJournal.record(f.recorder,witness);}catch(SQLException e){if(e.getErrorCode()!=4025)throw e;failed=true;}
                test("14","actual mirror insertion fault rolls back first receipt in the same transaction",failed&&receipts(0)&&balance()==(item?2:0));
                admin(f.admin,"ALTER TABLE "+AUTH+R+" DROP CONSTRAINT force_receipt_abort");
                test("15","recovery records exactly one paired receipt without modifying stock or settling payment twice",OpeningSaveJournal.record(f.recorder,witness)==Finish.RECORDED&&receipts(1)&&balance()==(item?2:0));
                test("16","original inventory operation is still unavailable after both receipts commit",OpeningSaveJournal.reserve(f.recorder,plan).state()==Reserve.EXISTING_NO_REPLAY);
                test("17","short reread of the same witnessed commit is historical only",OpeningSaveJournal.record(f.recorder,witness)==Finish.HISTORICAL_ONLY);
                return true;
            },ok->{if(last)finish();else halt(88,"AFTER BOTH RECEIPTS");});
        });
    }
    void finish(){f.thread.shutdown();f.gt.method_36036();}
    static void run(WeightedOpeningGameTest.Fixture f,String phase)throws Exception{
        var test=new CopiedSaveCheck(f,phase);if(phase.endsWith("begin"))test.begin();else test.recover();
    }
}
