package dev.igs.crates.neowitness;

import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.loading.LoadingModList;
import dev.igs.recovery.CurrentOwnerOracle;
import dev.igs.recovery.CurrentOwnerOracle.*;
import static dev.igs.crates.neowitness.MixedQuote.*;
import static dev.igs.crates.neowitness.ModernMixedWitness.*;
import static dev.igs.crates.neowitness.ReceiptObserver.State.*;

public final class NativeMixedProof {
    private static final UUID OWNER=new UUID(0x4e656f466f726765L,10),SERIAL=new UUID(0x4e656f466f726765L,11);
    private static RegistryAccess reg;
    private static Path root,save,canonical;
    private static CurrentOwnerOracle oracle;
    private static ReceiptObserver.LocalEndpoint endpoint;
    private static final int[] AWARD={2,4,6};
    private static final long[] TIME={1,10,20};
    private record Evidence(MixedQuote q,ModernSavedWitness.Pair p){}
    private static UUID attempt(long g){return new UUID(0x6e656f2d6d697831L,g);}
    private static UUID lease(long g){return new UUID(0x6e656f2d6d697832L,g);}
    private static void ck(String key,String label,boolean success){
        if(!success)throw new AssertionError(key+" "+label);System.out.println("PASS "+key+" "+label);
    }
    private static byte[] zip(CompoundTag t)throws IOException{
        var out=new ByteArrayOutputStream();NbtIo.writeCompressed(t,out);return out.toByteArray();
    }
    private static CompoundTag rootDoc(){
        return NativeAndSqlProof.baseShell(OWNER);
    }
    private static TreeMap<Integer,CompoundTag> inventory(CompoundTag d){
        var map=new TreeMap<Integer,CompoundTag>();var list=d.getList("Inventory",Tag.TAG_COMPOUND);
        for(int j=0;j<list.size();j++){var t=list.getCompound(j);map.put(Byte.toUnsignedInt(t.getByte("Slot")),t);}return map;
    }
    private static CompoundTag withItems(CompoundTag d,TreeMap<Integer,CompoundTag> inv){
        var list=new ListTag();inv.values().forEach(list::add);var out=d.copy();out.put("Inventory",list);return out;
    }
    private static CompoundTag stock(int slot,Item item,int count,String field,CompoundTag value){
        var stack=new ItemStack(item,count);
        if(field!=null){var outer=new CompoundTag();outer.put(field,value);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(outer));}
        var raw=(CompoundTag)stack.save(reg);raw.putByte("Slot",(byte)slot);return raw;
    }
    private static CompoundTag first(int iron,UUID key){
        var map=new TreeMap<Integer,CompoundTag>();
        if(iron>0)map.put(ITEM_SLOT,stock(ITEM_SLOT,Items.IRON_INGOT,iron,null,null));
        if(key!=null)map.put(KEY_SLOT,stock(KEY_SLOT,Items.TRIAL_KEY,1,KEY,issued(OWNER,key)));
        map.put(5,stock(5,Items.APPLE,1,null,null));
        return withItems(rootDoc(),map);
    }
    private static CompoundTag apply(CompoundTag old,MixedQuote q){
        var inv=inventory(old);
        if(q.mode()==Mode.ITEM_COST){
            if(q.count()==TAKE)inv.remove(ITEM_SLOT);
            else inv.put(ITEM_SLOT,stock(ITEM_SLOT,Items.IRON_INGOT,q.count()-TAKE,null,null));
        }
        if(q.mode()==Mode.ISSUED_KEY)inv.remove(KEY_SLOT);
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
        var image=ModernSavedWitness.image(b,OWNER,reg);var mode=Mode.values()[index];
        int count=mode==Mode.ITEM_COST?image.inventory().get(ITEM_SLOT).getInt("count"):mode==Mode.ISSUED_KEY?1:0;
        return new Shape(OWNER,attempt(index+1),lease(index+1),mode.name(),index+1,index==0?null:attempt(index),mode==Mode.ISSUED_KEY?SERIAL:null,
            AWARD[index],count,image.hash(),others(image,debit(mode),AWARD[index]));
    }
    private static Shape shape(MixedQuote q){
        return new Shape(q.owner(),q.attempt(),q.lease(),q.mode().name(),q.generation(),q.prior(),q.serial(),q.award(),q.count(),q.base(),q.other());
    }
    private static MixedQuote verified(Shape s,Planned o){
        var q=new MixedQuote(s.owner(),s.attempt(),s.lease(),Mode.valueOf(s.mode()),s.generation(),s.prior(),s.serial(),s.award(),s.count(),s.base(),s.others(),MixedTiming.Pin.parse(o.pin()));
        if(!q.binding().equals(o.binding())||!q.scopeHash().equals(o.scopeHash()))throw new AssertionError("Current Fabric wire disagreement");
        return q;
    }
    private static MixedQuote rebase(MixedQuote q,CompoundTag b,int count)throws Exception{
        var old=ModernSavedWitness.image(zip(b),OWNER,reg);
        return new MixedQuote(q.owner(),q.attempt(),q.lease(),q.mode(),q.generation(),q.prior(),q.serial(),q.award(),count,old.hash(),
            others(old,q.debit(),q.award()),q.pin());
    }
    private static void savePair(Path directory,byte[] now,byte[] old)throws IOException{
        Files.write(directory.resolve(OWNER+".dat"),now);Files.write(directory.resolve(OWNER+".dat_old"),old);
    }
    private static MixedReceiptObserver.Seen seen(Path d,MixedQuote q){
        return MixedReceiptObserver.observe(endpoint,System.getenv("NEOW_READ"),d,q,reg);
    }
    private static MixedReceiptObserver.Seen seen(MixedQuote q){return seen(save,q);}
    private static Evidence restore(int index)throws Exception{
        byte[] old=Files.readAllBytes(root.resolve("generations/g"+index)),now=Files.readAllBytes(root.resolve("generations/g"+(index+1)));
        var q=verified(shape(index,old),oracle.stored(attempt(index+1)));
        return new Evidence(q,inspect(now,old,q,reg));
    }
    private static CompoundTag slot(CompoundTag t,int slot){return Objects.requireNonNull(inventory(t).get(slot));}
    private interface Action{void run()throws Exception;}
    private static boolean refused(Action a)throws Exception{
        try{a.run();return false;}catch(IOException|IllegalArgumentException good){return true;}
    }
    private static boolean alter(CompoundTag a,byte[] old,MixedQuote q,Consumer<CompoundTag> f)throws Exception{
        var x=a.copy();f.accept(x);return refused(()->inspect(zip(x),old,q,reg));
    }
    private static void nativeItem(MixedQuote q,CompoundTag post,byte[] old)throws Exception {
        ck("M01","Minecraft 1.21.1 patched native component codec loads on Java21 only",Runtime.version().feature()==21
            &&SharedConstants.getCurrentVersion().getDataVersion().getVersion()==3955
            &&ItemStack.class.getProtectionDomain().getCodeSource().getLocation().toString().endsWith("neoforge-21.1.250-server.jar"));
        var p=ModernSavedWitness.readMixed(save,q,reg);
        ck("M02","actual native int count shrinks exact eight iron to five while prior gold and issued key are preserved",
            p.backup().equals(q.base())&&slot(post,ITEM_SLOT).contains("count",Tag.TAG_INT)&&slot(post,ITEM_SLOT).getInt("count")==5
            &&slot(post,AWARD[0]).equals(slot(ModernSavedWitness.decode(old),AWARD[0]))
            &&slot(post,KEY_SLOT).equals(slot(ModernSavedWitness.decode(old),KEY_SLOT)));
        ck("M03","wrong debit quantity, no debit, and legacy count each fail native product validation",
            alter(post,old,q,n->slot(n,ITEM_SLOT).putInt("count",6))&&alter(post,old,q,n->slot(n,ITEM_SLOT).putInt("count",8))
            &&alter(post,old,q,n->{var t=slot(n,ITEM_SLOT);t.remove("count");t.putByte("Count",(byte)5);}));
        ck("M04","valid different native payment item, stack metadata, and unaffected native slot drift each fail",
            alter(post,old,q,n->slot(n,ITEM_SLOT).putString("id","minecraft:gold_ingot"))
            &&alter(post,old,q,n->slot(n,ITEM_SLOT).put("components",slot(n,KEY_SLOT).get("components").copy()))
            &&alter(post,old,q,n->slot(n,5).putInt("count",2)));
        ck("M05","no effective reward, unchanged world bytes, and wrong reviewed rarity each fail",
            refused(()->inspect(old,old,q,reg))&&alter(post,old,q,n->n.putFloat("Health",19))
            &&alter(post,old,q,n->custom(slot(n,q.award())).getCompound(MARKER).putString("rarity","ordinary")));
        var hypothetical=withItems(rootDoc(),inventory(ModernSavedWitness.decode(old)));
        var quoted=slot(hypothetical,ITEM_SLOT);quoted.putInt("count",3);
        var sq=rebase(q,hypothetical,3);var reduced=apply(hypothetical,sq);
        ck("M06","native full three iron debit is entirely absent, not a zero-count ghost residue",
            !inventory(reduced).containsKey(ITEM_SLOT)&&inspect(zip(reduced),zip(hypothetical),sq,reg).backup().equals(sq.base())
            &&refused(()->{var map=inventory(reduced);var ghost=quoted.copy();ghost.putInt("count",0);map.put(ITEM_SLOT,ghost);
                inspect(zip(withItems(reduced,map)),zip(hypothetical),sq,reg);}));
        ck("M07","unknown registry, invalid component and attached data are rejected on the exact mixed path",
            refused(()->inspect(zip(post),old,q,RegistryAccess.EMPTY))&&alter(post,old,q,n->slot(n,q.award()).putString("components","wrong"))
            &&alter(post,old,q,n->n.put("neoforge:attachments",new CompoundTag())));
    }
    private static void nativeIssued(MixedQuote q,CompoundTag post,byte[] old)throws Exception{
        var before=ModernSavedWitness.decode(old);
        var key=slot(before,KEY_SLOT).copy();key.remove("Slot");
        var actual=ItemStack.parse(reg,key).orElseThrow();
        ck("M08","actual NeoForge registry-native trial key retains exact scoped serial custom data and is removed, no iron spend",
            actual.getItem()==Items.TRIAL_KEY&&actual.getCount()==1&&actual.get(DataComponents.CUSTOM_DATA).copyTag().getCompound(KEY).equals(issued(OWNER,SERIAL))
            &&!inventory(post).containsKey(KEY_SLOT)&&slot(post,ITEM_SLOT).equals(slot(before,ITEM_SLOT)));
        ck("M09","wrong issued serial cannot be disguised by recalculating file and quote digest",
            refused(()->{var wrong=before.copy();custom(slot(wrong,KEY_SLOT)).getCompound(KEY).putString("serial",attempt(29).toString());
                var x=rebase(q,wrong,1);inspect(zip(apply(wrong,x)),zip(wrong),x,reg);}));
        ck("M10","corrupt issuer origin and forged other owner both rejected independently of base binding",
            refused(()->{var wrong=before.copy();custom(slot(wrong,KEY_SLOT)).getCompound(KEY).putString("origin","MAP_IMPORT");
                var x=rebase(q,wrong,1);inspect(zip(apply(wrong,x)),zip(wrong),x,reg);})&&
            refused(()->{var wrong=before.copy();custom(slot(wrong,KEY_SLOT)).getCompound(KEY).putString("owner",attempt(20).toString());
                var x=rebase(q,wrong,1);inspect(zip(apply(wrong,x)),zip(wrong),x,reg);}));
        ck("M11","duplicate scoped key across inventory slots and additional legacy Bukkit-like key data are each refused",
            refused(()->{var map=inventory(before.copy());map.put(7,stock(7,Items.TRIAL_KEY,1,KEY,issued(OWNER,SERIAL)));var wrong=withItems(before,map);
                var x=rebase(q,wrong,1);inspect(zip(apply(wrong,x)),zip(wrong),x,reg);})&&
            refused(()->{var wrong=before.copy();custom(slot(wrong,KEY_SLOT)).put(LEGACY,new CompoundTag());var x=rebase(q,wrong,1);
                inspect(zip(apply(wrong,x)),zip(wrong),x,reg);}));
        ck("M12","retaining the physical key, hidden unrelated metadata, or treating source schema as Forge legacy cannot bind",
            refused(()->{var map=inventory(post.copy());map.put(KEY_SLOT,slot(before,KEY_SLOT));
                inspect(zip(withItems(post,map)),old,q,reg);})&&alter(post,old,q,n->custom(slot(n,q.award())).putString("other","unsupported"))
            &&alter(post,old,q,n->n.putInt("DataVersion",3465)));
        ck("M13","physical issued stack of two yields no consume even with adjusted digest and fixture quote",
            refused(()->{var wrong=before.copy();slot(wrong,KEY_SLOT).putInt("count",2);var x=rebase(q,wrong,1);inspect(zip(apply(wrong,x)),zip(wrong),x,reg);}));
        ck("M14","wrong predecessor, retained key after moved slot, and changed native world shell cannot pass",
            alter(post,old,q,n->custom(slot(n,q.award())).getCompound(MARKER).putString("previous",attempt(90).toString()))&&
            refused(()->{var map=inventory(post.copy());var moved=slot(before,KEY_SLOT).copy();moved.putByte("Slot",(byte)8);map.put(8,moved);
                inspect(zip(withItems(post,map)),old,q,reg);})&&alter(post,old,q,n->n.putInt("SelectedItemSlot",8)));
    }
    private static void execute(String sql)throws SQLException{
        try(var c=CurrentOwnerOracle.admin();var s=c.createStatement()){s.executeUpdate(sql);}
    }
    private static void isolatedCorruption(String sql)throws SQLException {
        try(var c=CurrentOwnerOracle.admin();var s=c.createStatement()){
            s.execute("SET SESSION foreign_key_checks=0");s.executeUpdate(sql);
        }
    }
    private static long scalar(String sql)throws SQLException{
        try(var c=CurrentOwnerOracle.admin();var s=c.createStatement();var r=s.executeQuery(sql)){
            if(!r.next())throw new SQLException("Fixture scalar absent");return r.getLong(1);
        }
    }
    private static String stateCounts()throws SQLException {
        return scalar("SELECT COUNT(*) FROM mixed_intent")+":"+scalar("SELECT COUNT(*) FROM mixed_receipt")
            +":"+scalar("SELECT COUNT(*) FROM igs_slot_authority_qa.mixed_receipt")+":"+scalar("SELECT SUM(quantity) FROM virtual_key_balance");
    }
    private static void before()throws Exception{
        oracle.seed(OWNER,SERIAL);
        byte[] old=zip(first(8,SERIAL));Files.write(root.resolve("generations/g0"),old);
        for(int index=0;index<3;index++){
            oracle.clock(TIME[index]);
            var s=shape(index,old);
            if(index==1)ck("X01","exact owner MariaDB DAILY clock withholds the earlier gold before the next weighted draw",oracle.dailyHeld(s));
            var planned=oracle.plan(s);var q=verified(s,planned);
            ck("X0"+(2+index),"current owner exact Fabric SQL wire, scoped digest and reviewed pin agree on NeoForge generation "+(index+1),
                q.pin().chosen()==(CurrentOwnerOracle.T+TIME[index])*1000&&q.pin().before().equals(index==0?MixedTiming.EMPTY:new MixedTiming.Window(-1,index))
                &&q.pin().digest().equals(oracle.activeReview())&&q.pin().kind().seconds()==-1&&oracle.draws()==2*(index+1)
                &&q.item().equals(List.of("minecraft:gold_ingot","minecraft:emerald","minecraft:diamond").get(index)));
            var post=apply(ModernSavedWitness.decode(old),q);var now=zip(post);
            savePair(save,now,old);Files.write(root.resolve("generations/g"+(index+1)),now);
            if(index==1)savePair(root.resolve("stale/playerdata"),now,old);
            if(index==1)nativeItem(q,post,old);if(index==2)nativeIssued(q,post,old);
            var p=ModernSavedWitness.readMixed(save,q,reg);
            ck("X0"+(5+index),"without independent protected admission and reservation, bounded native pair alone is HOLD",
                seen(q).state()==HOLD&&oracle.reserve(s,planned.pin()).equals("HOLD"));
            oracle.admit(s,planned);
            ck("X%02d".formatted(8+index),"current owner fixture reserves without completing and observer still awaits separately protected raw bytes",
                oracle.reserve(s,planned.pin()).equals("RESERVED_ONLY")&&oracle.reserve(s,planned.pin()).equals("ALREADY_RESERVED_ONLY")&&seen(q).state()==HOLD);
            Files.writeString(root.resolve("generations/wire"),index+" "+q.debit()+" "+q.award()+" "+q.other()+"\n",
                StandardOpenOption.CREATE,StandardOpenOption.APPEND);
            oracle.authorize(s,planned,p.canonical(),p.backup());
            ck("X"+(11+index),"exact native source pair and protected read-only receipt match without both terminals",
                seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY&&p.equals(seen(q).files())&&seen(q).finish()==null);
            if(index<2){
                ck("X"+(14+index),"owner fixture supplies identical twins and observer recognizes only immutable paired history",
                    oracle.record(s,planned.pin(),p.canonical(),p.backup()).equals("RECORDED_ONLY")&&seen(q).state()==EXACT_PAIRED_HISTORY_ONLY);
                if(index==0)ck("X16","actual signed TLS MariaDB receipt retains pinned America/New_York 23-hour spring deadline",
                    seen(q).dailyUntil()==CurrentOwnerOracle.MORNING&&seen(q).finish()==(CurrentOwnerOracle.T+1)*1000);
            }else{
                oracle.changeCatalog();
                ck("X17","removed weighted diamond remains the exact pinned quote, no draws and no observer write",
                    oracle.removedReward(q.pin().name())&&oracle.replay(s).equals(planned)&&oracle.draws()==6&&seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY);
                ck("X18","independent report will not treat exact old ITEM_COST native bytes as latest after ISSUED_KEY is reserved",
                    seen(root.resolve("stale/playerdata"),restore(1).q()).state()==HOLD);
                byte[] modified=now.clone();modified[4]^=1;
                Files.write(canonical,modified);
                ck("X19","semantically identical recompressed detached NBT is held when protected raw bytes do not match",
                    inspect(modified,old,q,reg).canonical().equals(FreeQuote.sha(modified))&&seen(q).state()==HOLD);
                Files.write(canonical,now);
                execute("UPDATE igs_slot_authority_qa.gate_epoch SET active=0");
                ck("X20","stale inactive protected epoch withholds exact otherwise approved current generation",seen(q).state()==HOLD);
                execute("UPDATE igs_slot_authority_qa.gate_epoch SET active=1");
                var numeric=new ReceiptObserver.LocalEndpoint("127.0.0.1",endpoint.port(),endpoint.ca());
                var untrusted=new ReceiptObserver.LocalEndpoint("localhost",endpoint.port(),Path.of(System.getenv("NEOW_WRONG_CA")));
                ck("X21","verified TLS host and CA mismatches remain fail closed",
                    MixedReceiptObserver.observe(numeric,System.getenv("NEOW_READ"),save,q,reg).state()==HOLD
                    &&MixedReceiptObserver.observe(untrusted,System.getenv("NEOW_READ"),save,q,reg).state()==HOLD);
                ck("X22","exact three-mode fixture reaches protected ISSUED pending before first crash, not a third terminal or restored credit",
                    "3:2:2:2".equals(stateCounts())&&seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY);
            }
            old=now;
        }
    }
    private static void resume()throws Exception{
        var e=restore(2);var q=e.q();var p=e.p();oracle.clock(20);
        ck("P01","fresh isolated NeoForge ABI JVM after real MariaDB SIGKILL sees same pending issued proof and two old paired terminals",
            "3:2:2:2".equals(stateCounts())&&seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY&&p.equals(seen(q).files()));
        String target=" WHERE attempt=UNHEX('"+HexFormat.of().formatHex(FreeQuote.id(q.attempt()))+"')";
        long time=(CurrentOwnerOracle.T+20)*1000;
        execute("INSERT INTO mixed_receipt SELECT attempt,binding,primary_bytes,backup_bytes,"+time+",0 FROM igs_slot_authority_qa.mixed_observed"+target);
        ck("P02","current one-sided terminal is HOLD even if its native bytes are exact",seen(q).state()==HOLD);
        execute("INSERT INTO igs_slot_authority_qa.mixed_receipt SELECT attempt,binding,primary_bytes,backup_bytes,"+time+",1 FROM igs_slot_authority_qa.mixed_observed"+target);
        ck("P03","mismatched receipt daily deadline is never accepted or corrected by observer",seen(q).state()==HOLD);
        execute("DELETE FROM igs_slot_authority_qa.mixed_receipt"+target);
        execute("DELETE FROM mixed_receipt"+target);
        String first=" WHERE attempt=UNHEX('"+HexFormat.of().formatHex(FreeQuote.id(attempt(1)))+"')";
        execute("UPDATE igs_slot_authority_qa.mixed_receipt SET daily_until=daily_until+1"+first);
        ck("P04","altered ancestor DAILY pair blocks latest even though its current authoritative native pair is exact",seen(q).state()==HOLD);
        execute("UPDATE igs_slot_authority_qa.mixed_receipt SET daily_until=daily_until-1"+first);
        isolatedCorruption("UPDATE igs_slot_authority_qa.mixed_issuer SET realm='stale-issuer-realm'");
        ck("P05","changed separate issuer realm cannot replay a native serial",seen(q).state()==HOLD);
        isolatedCorruption("UPDATE igs_slot_authority_qa.mixed_issuer SET realm='isolated-slot-realm'");
        execute("UPDATE weighted_plan SET scope_hash=UNHEX(REPEAT('00',32))"+target);
        ck("P06","detached observer refuses an exact content match with an altered protected selection scope",seen(q).state()==HOLD);
        execute("UPDATE weighted_plan SET scope_hash=UNHEX('"+q.scopeHash()+"')"+target);
        try(var c=CurrentOwnerOracle.witness();var s=c.createStatement()){
            boolean noWrites=false;try{s.executeUpdate("UPDATE mixed_intent SET owner=owner WHERE 1=0");}catch(SQLException denied){noWrites=true;}
            ck("P07","read observer SQL TLS identity denied a no-op update",noWrites);
        }
        ck("P08","independent writer's first legitimate exact paired terminal is observed, not created by the observer",
            oracle.record(shape(q),q.pin().wire(),p.canonical(),p.backup()).equals("RECORDED_ONLY")&&seen(q).state()==EXACT_PAIRED_HISTORY_ONLY
            &&seen(q).finish()==time&&seen(q).dailyUntil()==0);
        ck("P09","restored quote remains exact after current catalog removed the selected gem; writer replay records nothing new",
            oracle.replay(shape(q)).binding().equals(q.binding())
            &&oracle.record(shape(q),q.pin().wire(),p.canonical(),p.backup()).equals("HISTORICAL_ONLY")&&"3:3:3:2".equals(stateCounts()));
    }
    private static void verify()throws Exception {
        var e=restore(2);var q=e.q();var p=e.p();
        ck("P10","after second daemon crash and fresh Java21 instance immutable issued history, exact raw hashes and receipt clock survive",
            p.equals(seen(q).files())&&seen(q).state()==EXACT_PAIRED_HISTORY_ONLY&&seen(q).finish()==(CurrentOwnerOracle.T+20)*1000);
        oracle.clock(1800000);
        var next=new Shape(OWNER,attempt(4),lease(4),"FREE_VIRTUAL",4,q.attempt(),null,8,0,p.canonical(),"0".repeat(64));
        ck("P11","actual owner protected plan remains hard-permanently capped even far past DAILY deadline, without a fourth attempt",
            oracle.permanentAtCap(next)&&"3:3:3:2".equals(stateCounts())&&scalar("SELECT COUNT(*) FROM vote_key_receipt")==0);
    }
    public static void main(String[] args)throws Exception {
        LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();reg=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        root=Path.of(args[1]);save=root.resolve("playerdata");canonical=save.resolve(OWNER+".dat");
        endpoint=new ReceiptObserver.LocalEndpoint("localhost",Integer.parseInt(System.getenv("NEOW_PORT")),Path.of(System.getenv("NEOW_CA")));
        oracle=new CurrentOwnerOracle(Path.of("fixtures/review-a.weights"),Path.of("fixtures/review-b.weights"));
        switch(args[0]){case "before"->before();case "resume"->resume();case "verify"->verify();default->throw new IllegalArgumentException();}
    }
}
