package dev.igs.crates.forgewitness;

import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import dev.igs.recovery.CurrentOwnerOracle;
import dev.igs.recovery.CurrentOwnerOracle.*;
import static dev.igs.crates.forgewitness.MixedQuote.*;
import static dev.igs.crates.forgewitness.LegacyMixedWitness.*;
import static dev.igs.crates.forgewitness.ReceiptObserver.State.*;

public final class NativeMixedProof {
    private static final UUID OWNER=new UUID(0x466f726765313139L,11),SERIAL=new UUID(0x466f726765313139L,12);
    private static Path root,save,canonical;
    private static CurrentOwnerOracle oracle;
    private static ReceiptObserver.LocalEndpoint endpoint;
    private static final int[] AWARD={2,4,6};
    private static final long[] TIME={1,10,20};
    private record Evidence(MixedQuote q,LegacySavedWitness.Pair p){}
    private static UUID attempt(long g){return new UUID(0x666f726765713139L,g);}
    private static UUID lease(long g){return new UUID(0x666f7267656c3139L,g);}
    private static void ck(String key,String label,boolean success){
        if(!success)throw new AssertionError(key+" "+label);System.out.println("PASS "+key+" "+label);
    }
    private static byte[] zip(CompoundTag t)throws IOException{
        var out=new ByteArrayOutputStream();NbtIo.writeCompressed(t,out);return out.toByteArray();
    }
    private static ListTag xyz(double... vs){var l=new ListTag();for(var v:vs)l.add(DoubleTag.valueOf(v));return l;}
    private static ListTag rot(float... vs){var l=new ListTag();for(var v:vs)l.add(FloatTag.valueOf(v));return l;}
    private static CompoundTag rootDoc(){
        var n=new CompoundTag();n.putInt("DataVersion",3120);n.putUUID("UUID",OWNER);
        n.putString("Dimension","minecraft:overworld");n.put("Pos",xyz(0.5,64,2.5));n.put("Motion",xyz(0,0,0));n.put("Rotation",rot(0,0));
        n.putFloat("Health",20);n.putShort("Fire",(short)-20);n.putShort("Air",(short)300);
        n.putBoolean("OnGround",true);n.putInt("SelectedItemSlot",0);return n;
    }
    private static TreeMap<Integer,CompoundTag> inventory(CompoundTag d){
        var map=new TreeMap<Integer,CompoundTag>();var list=d.getList("Inventory",Tag.TAG_COMPOUND);
        for(int j=0;j<list.size();j++){var t=list.getCompound(j);map.put(Byte.toUnsignedInt(t.getByte("Slot")),t);}return map;
    }
    private static CompoundTag withItems(CompoundTag d,TreeMap<Integer,CompoundTag> inv){
        var list=new ListTag();inv.values().forEach(list::add);var out=d.copy();out.put("Inventory",list);return out;
    }
    private static CompoundTag stock(int slot,Item item,int count,String field,CompoundTag value){
        var stack=new ItemStack(item,count);if(field!=null)stack.getOrCreateTag().put(field,value);
        var raw=stack.save(new CompoundTag());raw.putByte("Slot",(byte)slot);return raw;
    }
    private static CompoundTag first(int iron){
        var map=new TreeMap<Integer,CompoundTag>();if(iron>0)map.put(ITEM_SLOT,stock(ITEM_SLOT,Items.IRON_INGOT,iron,null,null));
        map.put(5,stock(5,Items.APPLE,1,null,null));return withItems(rootDoc(),map);
    }
    private static CompoundTag apply(CompoundTag old,MixedQuote q){
        if(q.mode()==Mode.ISSUED_KEY)throw new IllegalArgumentException("Unsupported carrier");
        var inv=inventory(old);
        if(q.mode()==Mode.ITEM_COST){
            if(q.count()==TAKE)inv.remove(ITEM_SLOT);
            else inv.put(ITEM_SLOT,stock(ITEM_SLOT,Items.IRON_INGOT,q.count()-TAKE,null,null));
        }
        var prize=switch(q.item()){
            case "minecraft:gold_ingot"->Items.GOLD_INGOT;
            case "minecraft:emerald"->Items.EMERALD;
            case "minecraft:diamond"->Items.DIAMOND;
            default->throw new AssertionError();
        };
        inv.put(q.award(),stock(q.award(),prize,q.reward(),MARKER,marker(q)));
        return withItems(old,inv);
    }
    private static int debit(Mode m){return switch(m){case FREE_VIRTUAL->-1;case ITEM_COST->ITEM_SLOT;case ISSUED_KEY->KEY_SLOT;};}
    private static Shape shape(int index,byte[] b)throws IOException{
        var image=LegacySavedWitness.image(b,OWNER,true);var mode=Mode.values()[index];
        int count=mode==Mode.ITEM_COST?image.inventory().get(ITEM_SLOT).getByte("Count"):mode==Mode.ISSUED_KEY?1:0;
        return new Shape(OWNER,attempt(index+1),lease(index+1),mode.name(),index+1,index==0?null:attempt(index),mode==Mode.ISSUED_KEY?SERIAL:null,
            AWARD[index],count,image.hash(),others(image,debit(mode),AWARD[index]));
    }
    private static Shape shape(MixedQuote q){
        return new Shape(q.owner(),q.attempt(),q.lease(),q.mode().name(),q.generation(),q.prior(),q.serial(),q.award(),q.count(),q.base(),q.other());
    }
    private static MixedQuote verified(Shape s,Planned o){
        var q=new MixedQuote(s.owner(),s.attempt(),s.lease(),Mode.valueOf(s.mode()),s.generation(),s.prior(),s.serial(),s.award(),s.count(),s.base(),s.others(),MixedTiming.Pin.parse(o.pin()));
        if(!q.binding().equals(o.binding())||!q.scopeHash().equals(o.scopeHash()))throw new AssertionError("Current weighted wire disagreement");
        return q;
    }
    private static MixedQuote rebase(MixedQuote q,CompoundTag b,int count)throws Exception{
        var old=LegacySavedWitness.image(zip(b),OWNER,true);
        return new MixedQuote(q.owner(),q.attempt(),q.lease(),q.mode(),q.generation(),q.prior(),q.serial(),q.award(),count,old.hash(),
            others(old,q.debit(),q.award()),q.pin());
    }
    private static void writePair(Path directory,byte[] now,byte[] old)throws IOException{
        Files.write(directory.resolve(OWNER+".dat"),now);Files.write(directory.resolve(OWNER+".dat_old"),old);
    }
    private static MixedReceiptObserver.Seen seen(Path d,MixedQuote q){return MixedReceiptObserver.observe(endpoint,System.getenv("F119_READ"),d,q);}
    private static MixedReceiptObserver.Seen seen(MixedQuote q){return seen(save,q);}
    private static Evidence restore(int index)throws Exception{
        byte[] old=Files.readAllBytes(root.resolve("generations/g"+index)),now=Files.readAllBytes(root.resolve("generations/g"+(index+1)));
        var q=verified(shape(index,old),oracle.stored(attempt(index+1)));
        return new Evidence(q,inspect(now,old,q));
    }
    private static CompoundTag slot(CompoundTag t,int slot){return Objects.requireNonNull(inventory(t).get(slot));}
    private interface Action{void run()throws Exception;}
    private static boolean refused(Action a)throws Exception{
        try{a.run();return false;}catch(IOException|IllegalArgumentException good){return true;}
    }
    private static boolean alter(CompoundTag a,byte[] old,MixedQuote q,Consumer<CompoundTag> f)throws Exception{
        var x=a.copy();f.accept(x);return refused(()->inspect(zip(x),old,q));
    }
    private static void nativeItem(MixedQuote q,CompoundTag post,byte[] old)throws Exception {
        ck("M01","Java17 detached authentic 1.19.2 SRG ItemStack and DataVersion 3120",
            Runtime.version().feature()==17&&SharedConstants.getCurrentVersion().getDataVersion().getVersion()==3120
            &&ItemStack.class.getProtectionDomain().getCodeSource().getLocation().toString().endsWith("server-1.19.2-20220805.130853-srg.jar"));
        var basis=LegacySavedWitness.decode(old);var iron=slot(post,ITEM_SLOT);var reward=slot(post,q.award());
        var p=LegacySavedWitness.readMixed(save,q);
        ck("M02","actual legacy native byte Count shrinks exact eight iron to five and keeps prior gold and other slots",
            p.backup().equals(q.base())&&iron.contains("Count",Tag.TAG_BYTE)&&iron.getByte("Count")==5&&ItemStack.of(iron).getCount()==5
            &&slot(post,AWARD[0]).equals(slot(basis,AWARD[0]))&&slot(post,5).equals(slot(basis,5)));
        var n=ItemStack.of(reward);
        ck("M03","weighted prize actual native stock emerald amount and exact legacy tag binding",n.getItem()==Items.EMERALD
            &&n.getCount()==4&&n.getTag()!=null&&marker(q).equals(n.getTag().getCompound(MARKER)));
        ck("M04","wrong debit, no debit and too-large debit each fail",
            alter(post,old,q,x->slot(x,ITEM_SLOT).putByte("Count",(byte)6))
            &&alter(post,old,q,x->slot(x,ITEM_SLOT).putByte("Count",(byte)8))
            &&alter(post,old,q,x->slot(x,ITEM_SLOT).putByte("Count",(byte)3)));
        ck("M05","a valid different registered item and a modern integer count cannot masquerade as legacy quoted iron",
            alter(post,old,q,x->slot(x,ITEM_SLOT).putString("id","minecraft:gold_ingot"))
            &&alter(post,old,q,x->{var t=slot(x,ITEM_SLOT);t.remove("Count");t.putInt("count",5);}));
        ck("M06","exact native tag, no capability aliases and no unexpected component shapes",
            alter(post,old,q,x->slot(x,ITEM_SLOT).put("ForgeCaps",new CompoundTag()))
            &&alter(post,old,q,x->slot(x,q.award()).put("components",new CompoundTag()))
            &&alter(post,old,q,x->slot(x,ITEM_SLOT).put("tag",new CompoundTag())));
        ck("M07","additional legacy tag metadata, altered pinned daily zone and incorrect predecessor fail independently",
            alter(post,old,q,x->custom(slot(x,q.award())).putString("extra","unknown"))
            &&alter(post,old,q,x->custom(slot(x,q.award())).getCompound(MARKER).putString("dailyZone","America/New_York"))
            &&alter(post,old,q,x->custom(slot(x,q.award())).getCompound(MARKER).putString("previous",attempt(9).toString())));
        ck("M08","unaffected native counts or well-formed unrelated world state cannot change",
            alter(post,old,q,x->slot(x,5).putByte("Count",(byte)2))&&alter(post,old,q,x->x.putFloat("Health",19))
            &&alter(post,old,q,x->x.put("Pos",xyz(1.5,64,2.5))));
        ck("M09","independent wrong DataVersion, missing shell, and unrelated format extension all fail",
            alter(post,old,q,x->x.putInt("DataVersion",3465))&&alter(post,old,q,x->x.remove("Air"))
            &&alter(post,old,q,x->x.put("ForgeData",new CompoundTag())));
        var h=basis.copy();var paid=slot(h,ITEM_SLOT);paid.putByte("Count",(byte)3);
        var q3=rebase(q,h,3);var zero=apply(h,q3);
        ck("M10","total three-iron spend deletes the native slot and refuses zero-count ghost residue",
            !inventory(zero).containsKey(ITEM_SLOT)&&inspect(zip(zero),zip(h),q3).backup().equals(q3.base())
            &&refused(()->{var map=inventory(zero);var ghost=paid.copy();ghost.putByte("Count",(byte)0);map.put(ITEM_SLOT,ghost);
                inspect(zip(withItems(zero,map)),zip(h),q3);}));
        ck("M11","malformed single-member gzip, reverse evidence and same prior file twice cannot pass",
            refused(()->inspect(old,old,q))&&refused(()->inspect(old,zip(post),q))
            &&refused(()->inspect(Arrays.copyOf(zip(post),10),old,q)));
        ck("M12","plain unrelated inventory ordering changes cannot masquerade as stock inventory encoding",
            alter(post,old,q,x->{var l=x.getList("Inventory",10);l.add(l.remove(0));}));
    }
    private static CompoundTag claimTag(){
        var n=new CompoundTag();n.putString("serial",SERIAL.toString());n.putString("owner",OWNER.toString());
        n.putString("world",REALM);n.putString("epoch",EPOCH);n.putString("crate",CATEGORY);
        n.putString("format",FORMAT);n.putString("origin",ORIGIN);n.putInt("slot",KEY_SLOT);return n;
    }
    @SuppressWarnings("deprecation")
    private static void carrierCases(MixedQuote q,byte[] minimum)throws Exception{
        @SuppressWarnings("removal") var claim=new ResourceLocation("minecraft","trial_key");
        ck("M13","authentic Minecraft 1.19.2 item registry has no trial_key, independent of SQL presence",!Registry.ITEM.containsKey(claim));
        var fixture=LegacySavedWitness.decode(minimum);var map=inventory(fixture);
        var substitute=stock(KEY_SLOT,Items.TRIPWIRE_HOOK,1,"igs_crates_fixture_issued_identity",claimTag());
        var unknown=substitute.copy();unknown.putString("id","minecraft:trial_key");
        map.put(KEY_SLOT,unknown);
        ck("M14","missing carrier cannot be decoded as air or restored by matching provenance text",
            ItemStack.of(unknown).isEmpty()&&refused(()->LegacySavedWitness.image(zip(withItems(fixture,map)),OWNER,true)));
        map.put(KEY_SLOT,substitute);
        ck("M15","real registered tripwire-hook lookalike does not authorize issued receipt, even with plausible full tags",
            ItemStack.of(substitute).getItem()==Items.TRIPWIRE_HOOK&&refused(()->inspect(minimum,zip(withItems(fixture,map)),q)));
        map.put(KEY_SLOT,stock(KEY_SLOT,Items.BLAZE_ROD,1,"PublicBukkitValues",claimTag()));
        ck("M16","legacy Bukkit-looking key and alternate registered blaze-rod are not inferred as issuance",
            refused(()->inspect(minimum,zip(withItems(fixture,map)),q)));
        ck("M17","inert read-only path rejects the unsupported issued mode before loading apparently valid save files",
            seen(q).state()==HOLD&&refused(()->LegacySavedWitness.readMixed(save,q)));
    }
    private static void execute(String sql)throws SQLException{
        try(var c=CurrentOwnerOracle.admin();var s=c.createStatement()){s.executeUpdate(sql);}
    }
    private static long scalar(String sql)throws SQLException{
        try(var c=CurrentOwnerOracle.admin();var s=c.createStatement();var r=s.executeQuery(sql)){
            if(!r.next())throw new SQLException("Fixture scalar absent");return r.getLong(1);
        }
    }
    private static String counts()throws SQLException {
        return scalar("SELECT COUNT(*) FROM mixed_intent")+":"+scalar("SELECT COUNT(*) FROM mixed_receipt")
            +":"+scalar("SELECT COUNT(*) FROM igs_slot_authority_qa.mixed_receipt")+":"+scalar("SELECT SUM(quantity) FROM virtual_key_balance");
    }
    private static void before()throws Exception{
        oracle.seed(OWNER,SERIAL);
        byte[] old=zip(first(8));Files.write(root.resolve("generations/g0"),old);
        for(int index=0;index<2;index++){
            oracle.clock(TIME[index]);var s=shape(index,old);
            if(index==1)ck("X01","current exact protected MariaDB DAILY eligibility withholds prior gold before next weighted draw",oracle.dailyHeld(s));
            var planned=oracle.plan(s);var q=verified(s,planned);
            ck("X%02d".formatted(index+2),"current verified distinct weighted plan wire and stock legacy save digests bind generation "+(index+1),
                q.pin().chosen()==(CurrentOwnerOracle.T+TIME[index])*1000&&q.pin().before().equals(index==0?MixedTiming.EMPTY:new MixedTiming.Window(-1,index))
                &&q.pin().digest().equals(oracle.activeReview())&&q.pin().kind().seconds()==-1&&oracle.draws()==2*(index+1)
                &&q.item().equals(index==0?"minecraft:gold_ingot":"minecraft:emerald"));
            var post=apply(LegacySavedWitness.decode(old),q);var now=zip(post);
            writePair(save,now,old);Files.write(root.resolve("generations/g"+(index+1)),now);
            if(index==0)writePair(root.resolve("stale/playerdata"),now,old);else nativeItem(q,post,old);
            var pair=LegacySavedWitness.readMixed(save,q);
            ck("X%02d".formatted(index+4),"native pair cannot authorize without separate exact reviewed admission",
                seen(q).state()==HOLD&&oracle.reserve(s,planned.pin()).equals("HOLD"));
            oracle.admit(s,planned);
            ck("X%02d".formatted(index+6),"protected SQL reservation remains HOLD without exact separate observed raw pair",
                oracle.reserve(s,planned.pin()).equals("RESERVED_ONLY")&&oracle.reserve(s,planned.pin()).equals("ALREADY_RESERVED_ONLY")&&seen(q).state()==HOLD);
            oracle.authorize(s,planned,pair.canonical(),pair.backup());
            ck("X%02d".formatted(index+8),"observed exact pair through SELECT-only TLS is explicitly not a terminal",
                seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY&&pair.equals(seen(q).files())&&seen(q).finish()==null);
            if(index==0){
                ck("X10","separate known fixture contains exact FREE predecessor paired once and records scoped Spring DAILY deadline",
                    oracle.record(s,planned.pin(),pair.canonical(),pair.backup()).equals("RECORDED_ONLY")
                    &&seen(q).state()==EXACT_PAIRED_HISTORY_ONLY&&seen(q).dailyUntil()==CurrentOwnerOracle.MORNING);
            }else{
                ck("X11","exact obsolete FREE snapshot pair is stale after approved current ITEM_COST reservation",
                    seen(root.resolve("stale/playerdata"),restore(0).q()).state()==HOLD);
                byte[] modified=now.clone();modified[4]^=1;Files.write(canonical,modified);
                ck("X12","equivalent native fallible recompression refuses nonexact separate protected bytes",
                    inspect(modified,old,q).canonical().equals(FreeQuote.sha(modified))&&seen(q).state()==HOLD);
                Files.write(canonical,now);
                execute("UPDATE igs_slot_authority_qa.gate_epoch SET active=0");
                ck("X13","inactive protected realm epoch vetoes actual valid current item witness",seen(q).state()==HOLD);
                execute("UPDATE igs_slot_authority_qa.gate_epoch SET active=1");
                var numeric=new ReceiptObserver.LocalEndpoint("127.0.0.1",endpoint.port(),endpoint.ca());
                var untrusted=new ReceiptObserver.LocalEndpoint("localhost",endpoint.port(),Path.of(System.getenv("F119_WRONG_CA")));
                ck("X14","actual TLS numeric-host and wrong-CA negatives withhold legacy observation",
                    MixedReceiptObserver.observe(numeric,System.getenv("F119_READ"),save,q).state()==HOLD
                    &&MixedReceiptObserver.observe(untrusted,System.getenv("F119_READ"),save,q).state()==HOLD);
                ck("X15","before actual crash two immutable attempts but just first terminal, unchanged synthetic virtual balance",
                    "2:1:1:2".equals(counts())&&seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY);
            }
            old=now;
        }
    }
    private static void resume()throws Exception{
        var e=restore(1);var q=e.q();var p=e.p();oracle.clock(10);
        ck("P01","fresh Java17 after real MariaDB SIGKILL retains exact pending ITEM_COST raw observation and only FREE terminals",
            "2:1:1:2".equals(counts())&&seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY&&p.equals(seen(q).files()));
        String target=" WHERE attempt=UNHEX('"+HexFormat.of().formatHex(FreeQuote.id(q.attempt()))+"')";
        long time=(CurrentOwnerOracle.T+10)*1000;
        execute("INSERT INTO mixed_receipt SELECT attempt,binding,primary_bytes,backup_bytes,"+time+",0 FROM igs_slot_authority_qa.mixed_observed"+target);
        ck("P02","native pair exact but one-sided terminal remains HOLD without repair",seen(q).state()==HOLD);
        execute("INSERT INTO igs_slot_authority_qa.mixed_receipt SELECT attempt,binding,primary_bytes,backup_bytes,"+time+",1 FROM igs_slot_authority_qa.mixed_observed"+target);
        ck("P03","native pair exact but both lanes with conflicting timed history remain HOLD",seen(q).state()==HOLD);
        execute("DELETE FROM igs_slot_authority_qa.mixed_receipt"+target);execute("DELETE FROM mixed_receipt"+target);
        String first=" WHERE attempt=UNHEX('"+HexFormat.of().formatHex(FreeQuote.id(attempt(1)))+"')";
        execute("UPDATE igs_slot_authority_qa.mixed_receipt SET daily_until=daily_until+1"+first);
        ck("P04","corrupt DAILY predecessor invalidates current native observation even without item change",seen(q).state()==HOLD);
        execute("UPDATE igs_slot_authority_qa.mixed_receipt SET daily_until=daily_until-1"+first);
        execute("UPDATE weighted_plan SET scope_hash=UNHEX(REPEAT('00',32))"+target);
        ck("P05","altered reviewed scope digest invalidates exact official-SRG source-bound save proof",seen(q).state()==HOLD);
        execute("UPDATE weighted_plan SET scope_hash=UNHEX('"+q.scopeHash()+"')"+target);
        try(var c=CurrentOwnerOracle.witness();var st=c.createStatement()){
            boolean noWrites=false;try{st.executeUpdate("UPDATE mixed_intent SET owner=owner WHERE 1=0");}catch(SQLException denied){noWrites=true;}
            ck("P06","fixture observer real TLS identity cannot perform even a no-op UPDATE",noWrites);
        }
        ck("P07","separate fixture alone can commit exact paired history without writing native saves",
            oracle.record(shape(q),q.pin().wire(),p.canonical(),p.backup()).equals("RECORDED_ONLY")&&seen(q).state()==EXACT_PAIRED_HISTORY_ONLY
            &&seen(q).finish()==time&&seen(q).dailyUntil()==0);
        ck("P08","repeat current weighted quote and archived completion are immutable and no more credits/receipts appear",
            oracle.replay(shape(q)).binding().equals(q.binding())
            &&oracle.record(shape(q),q.pin().wire(),p.canonical(),p.backup()).equals("HISTORICAL_ONLY")&&"2:2:2:2".equals(counts()));
    }
    private static void verify()throws Exception {
        var e=restore(1);var q=e.q();var p=e.p();
        ck("P09","second true MariaDB daemon crash/restart preserves exact paired ITEM_COST save, digest and receipt clock",
            p.equals(seen(q).files())&&seen(q).state()==EXACT_PAIRED_HISTORY_ONLY&&seen(q).finish()==(CurrentOwnerOracle.T+10)*1000);
        byte[] b=Files.readAllBytes(canonical);
        oracle.clock(20);var s=shape(2,b);var planned=oracle.plan(s);var impossible=verified(s,planned);
        oracle.admit(s,planned);
        ck("P10","exact independently authorized modern issued quote in synthetic SQL does not confer any Forge 1.19.2 native proof",
            oracle.reserve(s,planned.pin()).equals("RESERVED_ONLY")&&"3:2:2:2".equals(counts())&&seen(impossible).state()==HOLD);
        carrierCases(impossible,b);
        ck("P11","observer never mutates retained actual legacy evidence and deliberately unsupported issued quote has no terminal or effects",
            Arrays.equals(b,Files.readAllBytes(canonical))&&"3:2:2:2".equals(counts())&&scalar("SELECT COUNT(*) FROM vote_key_receipt")==0);
    }
    public static void main(String[] args)throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        root=Path.of(args[1]);save=root.resolve("playerdata");canonical=save.resolve(OWNER+".dat");
        endpoint=new ReceiptObserver.LocalEndpoint("localhost",Integer.parseInt(System.getenv("F119_PORT")),Path.of(System.getenv("F119_CA")));
        oracle=new CurrentOwnerOracle(Path.of("fixtures/review-a.weights"),Path.of("fixtures/review-b.weights"));
        switch(args[0]){case "before"->before();case "resume"->resume();case "verify"->verify();default->throw new IllegalArgumentException();}
    }
}
