package dev.igs.crates.preview;
import java.util.*;import java.sql.*;import java.io.*;import java.nio.file.*;import java.util.concurrent.*;
import dev.igs.recovery.OfferMatrix;import dev.igs.recovery.CurrencySql;
import net.minecraft.nbt.*;import net.minecraft.world.item.*;
import static dev.igs.crates.preview.ItemCurrencyPlan.*;

public final class CurrencyCases{
 private CurrencyCases(){}
 static final String CFG="Items:\n  igs_metal:\n    Tag: {DataVersion: 4556, Value: '{id:\"minecraft:iron_ingot\",count:1}'}\n";
 static final String FEE=OfferMatrix.HEAD.replace("Type: key, Key: normal, Amount: 1","Type: currency, Currency: igs_metal, Amount: 3.0");
 static final String CRATE=FEE+OfferMatrix.row("gem","alpha","diamond",4);
 static final UUID O=new UUID(0x43555252454eL,100), A=new UUID(0x43555252454eL,101), L=new UUID(0x43555252454eL,102);
 interface Read{ItemOffer.QuoteBasis read(Path path,String name)throws Exception;}
 interface Try{void go()throws Exception;}
 static boolean denies(Try t)throws Exception{try{t.go();return false;}catch(IllegalArgumentException|NoSuchElementException e){return true;}}
 static void check(String id,String label,boolean ok){if(!ok)throw new AssertionError(id+" "+label);System.out.println("PASS "+id+" "+label);}
 static ItemOffer.QuoteBasis src(Path d,Read r,String crate,String provider)throws Exception{Files.writeString(d.resolve("crates/garden.yml"),crate);Files.writeString(d.resolve("currencies.yml"),provider);return r.read(d,"garden");}
 static CompoundTag row(StockWire w,ItemStack s,int i){var n=w.encode(s).copy();n.putByte("Slot",(byte)i);return n;}
 static CompoundTag doc(StockWire w,UUID own,ItemStack debit,boolean filled,int split){
  var d=new CompoundTag();d.putUUID("UUID",own);d.putInt("DataVersion",NativeStockProjection.version());var list=new ListTag();
  if(debit!=null)list.add(row(w,debit,0));list.add(row(w,new ItemStack(Items.TRIPWIRE_HOOK,1),3));
  if(filled)list.add(row(w,new ItemStack(Items.EMERALD,1),2));if(split>0)list.add(row(w,new ItemStack(Items.IRON_INGOT,split),5));d.put("Inventory",list);return d;
 }
 static byte[] export(CompoundTag d)throws IOException{var b=new ByteArrayOutputStream();NbtIo.writeCompressed(d,b);return b.toByteArray();}
 static NativeStockProjection.Image im(StockWire w,CompoundTag d)throws IOException{return NativeStockProjection.capture(export(d),w);}
 static Scope scoped(NativeStockProjection.Image im,UUID own,UUID attempt){return new Scope(own,attempt,new StockBasis(L,"isolated-slot-realm","isolated-slot-epoch-01",2,im.primary(),im.companions(0,2)),0);}
 static boolean refusedStock(StockWire w,ItemOffer.QuoteBasis b,ItemStack debit,boolean occupied,int split)throws Exception{var im=im(w,doc(w,O,debit,occupied,split));return observe(b,scoped(im,O,A),im,w).isEmpty();}
 static void run(String stage,Path home,StockWire w,Read r,ItemStack marked)throws Exception{
   var pre=stage.equals("before");var dir=home.resolve("currency-copy");var saved=home.resolve("detached-stock.nbt");
   if(pre){Files.createDirectories(dir.resolve("crates"));Files.writeString(dir.resolve("config.yml"),OfferMatrix.CONFIG);Files.write(saved,export(doc(w,O,new ItemStack(Items.IRON_INGOT,8),false,0)),StandardOpenOption.CREATE_NEW);}
   var bytes=Files.readAllBytes(saved);var image=NativeStockProjection.capture(bytes,w);var scope=scoped(image,O,A);
   var newer=src(dir,r,CRATE.replace("count:4","count:9"),CFG);var repriced=src(dir,r,CRATE.replace("3.0","4.0"),CFG);
   var gold=src(dir,r,CRATE,CFG.replace("iron_ingot","gold_ingot"));var source=src(dir,r,CRATE,CFG);
   var ob=observe(source,scope,image,w).orElseThrow();var other=observe(newer,scope,image,w).orElseThrow();
   var forecast=doc(w,O,new ItemStack(Items.IRON_INGOT,5),false,0);forecast.getList("Inventory",Tag.TAG_COMPOUND).add(row(w,new ItemStack(Items.DIAMOND,4),2));String expected=im(w,forecast).inventory();
   int port=Integer.parseInt(System.getenv("OFFER_PORT"));var api=verifiedLocal(port,System.getenv("CURRENCY_WRITE"),System.getenv("CURRENCY_READ"),System.getenv("OFFER_CA"));
   var multi=src(dir,r,CRATE+OfferMatrix.row("leaf","beta","emerald",2),CFG);src(dir,r,CRATE,CFG);
   UUID mo=new UUID(9,13),ma=new UUID(9,14);var mi=im(w,doc(w,mo,new ItemStack(Items.IRON_INGOT,8),false,0));var ms=scoped(mi,mo,ma);var mb=observe(multi,ms,mi,w).orElseThrow();
   var witness=home.resolve("synthetic-multichoice.txt");
   if(!pre){
     var old=api.history(scope).orElseThrow();
     check("CS11","new JVM after hard database restart recovers the historical 3-iron/4-diamond outcome and 8 starting iron, not a receipt",!old.currentlyReviewed()&&old.frozen().before()==8&&old.frozen().price().amount()==3&&old.frozen().quantity()==4&&old.frozen().projection().equals(expected));
     check("CS12","approved replacement source and unreviewed original both refuse replay of the old held binding",api.hold(other).isEmpty()&&api.hold(ob).isEmpty());
     CurrencySql.review(source.digest());
     check("CS13","reapproving exact original economics returns identical retained plan without reroll or right to spend",api.hold(ob).orElseThrow().equals(old.frozen())&&matches(api.history(scope).orElseThrow(),ob));
     check("CS14","independent postrestart SQL and native file verify three paired plans, no opening activity, existing virtual key unchanged and real inventory image unmodified",CurrencySql.audit(3)&&Arrays.equals(bytes,Files.readAllBytes(saved))&&!image.occupied(2));
     var frozen=api.history(ms).orElseThrow();CurrencySql.review(multi.digest());var same=api.hold(mb).orElseThrow();
     check("CS16","two-outcome reward and binding survive database restart exactly as earlier witnessed; fresh matching review does not reroll",
      !frozen.currentlyReviewed()&&same.equals(frozen.frozen())&&Files.readString(witness).equals(same.reward()+"/"+same.binding())&&CurrencySql.audit(3));return;
   }
   var fee=source.itemPrice().orElseThrow();
   check("CN01","two copied sources resolve the genuine 3-unit named currency to one native plain iron unit",fee.currency().equals("igs_metal")&&fee.material().equals("minecraft:iron_ingot")&&fee.amount()==3&&source.key().isEmpty()&&source.options().size()==1);
   check("CN02","changing only the real cost, provider unit or prize quantity independently changes item-domain identity",Set.of(source.digest(),newer.digest(),repriced.digest(),gold.digest()).size()==4);
   check("CN03","virtual-key cost declaration cannot supply an item price",denies(()->src(dir,r,OfferMatrix.HEAD+OfferMatrix.row("gem","alpha","diamond",4),CFG)));
   check("CN04","missing mapping or independent competing external currency declaration is refused",denies(()->src(dir,r,CRATE,CFG.replace("igs_metal","igs_other")))&&denies(()->src(dir,r,CRATE,CFG+"Currencies: {IGS_METAL: {}}\n")));
   check("CN05","fractional fee cannot be rounded into a payable cost",denies(()->src(dir,r,CRATE.replace("3.0","3.25"),CFG)));
   check("CN06","multi-unit definition, old data version and unproved provider metadata are refused",denies(()->src(dir,r,CRATE,CFG.replace("count:1","count:2")))&&denies(()->src(dir,r,CRATE,CFG.replace("4556","4000")))&&denies(()->src(dir,r,CRATE,CFG.replace("count:1","count:1,components:{}"))));
   check("CN07","alternative or compound costs cannot become one priced item",denies(()->src(dir,r,CRATE.replace("Rewards:\n","  more: {Enabled: true, Entries: {}}\nRewards:\n"),CFG))&&denies(()->src(dir,r,CRATE.replace("Rewards:\n","      more: {Type: currency, Currency: igs_metal, Amount: 1}\nRewards:\n"),CFG)));
   check("CN08","matching native item with insufficient count fails regardless of other inventory items",refusedStock(w,source,new ItemStack(Items.IRON_INGOT,2),false,0));
   check("CN09","sufficient wrong material or ordinary hook cannot substitute for actual iron",refusedStock(w,source,new ItemStack(Items.GOLD_INGOT,12),false,0)&&refusedStock(w,source,new ItemStack(Items.TRIPWIRE_HOOK,8),false,0));
   check("CN10","actual native custom name on otherwise matching iron refuses projection",refusedStock(w,source,marked,false,0));
   check("CN11","occupied destination prevents overwrite and split source prevents arbitrary debit selection",refusedStock(w,source,new ItemStack(Items.IRON_INGOT,8),true,0)&&refusedStock(w,source,new ItemStack(Items.IRON_INGOT,8),false,2));
   var alt=doc(w,O,new ItemStack(Items.IRON_INGOT,8),false,0);alt.getList("Inventory",Tag.TAG_COMPOUND).remove(1);
   check("CN12","removing independent companion inventory invalidates original byte lineage",observe(source,scope,im(w,alt),w).isEmpty());
   var foreign=im(w,doc(w,new UUID(8,9),new ItemStack(Items.IRON_INGOT,8),false,0));
   check("CN13","an unrelated stock UUID cannot supply the original owner's image",observe(source,scope,foreign,w).isEmpty());
   src(dir,r,CRATE,CFG);
   check("CN14","actual pinned detached Fabric reference and current native sources have identical economic digest despite different YAML order and labels",source.digest().equals("e567beaaaae61bf226ebadc8bb35fd1b45057b9b97dbb7235472f49d7b919835"));
   CurrencySql.creditOnly(O);
   check("CS01","a preexisting virtual key and native stock cannot create an item plan without positive review and enrollment",api.hold(ob).isEmpty()&&CurrencySql.audit(0));
   CurrencySql.review(source.digest());
   check("CS02","source review without owner enrollment refuses before selection",api.hold(ob).isEmpty()&&api.history(scope).isEmpty());
   CurrencySql.enroll(O);CurrencySql.epoch(false);
   check("CS03","inactive protected realm epoch refuses despite actual iron, recorded eligibility and current review",api.hold(ob).isEmpty());
   CurrencySql.epoch(true);CurrencySql.rejectTerm(true);
   boolean rejected=false;try{api.hold(ob);}catch(SQLException ex){if(ex.getErrorCode()!=4025)throw ex;rejected=true;}finally{CurrencySql.rejectTerm(false);}
   check("CS04","typed child insert failure atomically rolls back its already-inserted weighted parent",rejected&&CurrencySql.audit(0));
   var first=api.hold(ob).orElseThrow();var h=api.history(scope).orElseThrow();
   check("CS05","held result matches independent stock serialization of 8 to 5 iron plus 4 diamonds, without modifying original",h.frozen().equals(first)&&first.projection().equals(expected)&&matches(h,ob)&&h.currentlyReviewed()&&Arrays.equals(bytes,Files.readAllBytes(saved))&&image.occupied(0)&&!image.occupied(2));
   check("CS06","changed quantity or changed price cannot reinterpret frozen item economics",!matches(h,other)&&!matches(h,observe(repriced,scope,image,w).orElseThrow())&&api.hold(other).isEmpty());
   check("CS07","same owner with wrong attempt and different owner cannot recover the held history",api.history(new Scope(O,new UUID(7,7),scope.stock(),0)).isEmpty()&&api.history(new Scope(new UUID(7,8),A,scope.stock(),0)).isEmpty());
   check("CS08","reader cannot insert plans and writer cannot issue keys, admit opens, or read votes",CurrencySql.leastPrivilege());
   UUID otherOwner=new UUID(7,44),otherAttempt=new UUID(7,45);CurrencySql.enroll(otherOwner);var exact=im(w,doc(w,otherOwner,new ItemStack(Items.IRON_INGOT,3),false,0));var o2=observe(source,scoped(exact,otherOwner,otherAttempt),exact,w).orElseThrow();
   var joint=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
   try{Callable<Frozen> call=()->{joint.await(5,TimeUnit.SECONDS);return api.hold(o2).orElseThrow();};
     var one=pool.submit(call);var two=pool.submit(call);joint.countDown();var x=one.get(15,TimeUnit.SECONDS);var y=two.get(15,TimeUnit.SECONDS);
     var onlyReward=doc(w,otherOwner,null,false,0);onlyReward.getList("Inventory",Tag.TAG_COMPOUND).add(row(w,new ItemStack(Items.DIAMOND,4),2));
     check("CS09","two racing physical-stock requests with no virtual credit converge on one held plan; exact-price forecast removes only depleted input",x.equals(y)&&x.projection().equals(im(w,onlyReward).inventory())&&CurrencySql.audit(2));
   }finally{pool.shutdownNow();}
   CurrencySql.review(newer.digest());var old=api.history(scope).orElseThrow();
   check("CS10","new review withdraws current approval while immutable typed fee, award and inventory forecast remain intact",!old.currentlyReviewed()&&old.frozen().equals(first)&&!matches(old,ob));
   CurrencySql.review(multi.digest());CurrencySql.enroll(mo);var frozen=api.hold(mb).orElseThrow();
   var mforecast=doc(w,mo,new ItemStack(Items.IRON_INGOT,5),false,0);boolean gem=frozen.reward().equals("gem");
   mforecast.getList("Inventory",Tag.TAG_COMPOUND).add(row(w,new ItemStack(gem?Items.DIAMOND:Items.EMERALD,gem?4:2),2));
   check("CS15","server chooses between two eligible rewards and pins the selected native stack forecast; retry returns that exact binding",
    (gem||frozen.reward().equals("leaf"))&&frozen.quantity()==(gem?4:2)&&frozen.projection().equals(im(w,mforecast).inventory())&&api.hold(mb).orElseThrow().equals(frozen));
   Files.writeString(witness,frozen.reward()+"/"+frozen.binding(),StandardOpenOption.CREATE_NEW);
   CurrencySql.review(newer.digest());
 }
}
