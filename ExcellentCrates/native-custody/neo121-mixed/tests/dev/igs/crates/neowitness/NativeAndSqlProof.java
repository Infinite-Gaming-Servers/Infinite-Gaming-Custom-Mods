package dev.igs.crates.neowitness;

import dev.igs.recovery.*;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.GZIPOutputStream;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.loading.LoadingModList;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static dev.igs.crates.neowitness.ReceiptObserver.State.*;

public final class NativeAndSqlProof {
    // Publicly synthetic QA UUIDs, no live player or account.
    private static final UUID OWNER=UUID.fromString("10000000-0000-0000-0000-000000000121"),
        ATTEMPT=UUID.fromString("20000000-0000-0000-0000-000000000121"),LEASE=UUID.fromString("30000000-0000-0000-0000-000000000121");
    private static final String REALM=FreeQuote.REALM,EPOCH=FreeQuote.EPOCH;
    private static final int SLOT=4;
    private static Path save;
    private static RegistryAccess reg;
    private static ReceiptObserver.LocalEndpoint endpoint;
    private static final String RD="NEOW_READ", DBA="NEOW_DBA", REC="NEOW_RECORD", AUTH="NEOW_AUTH";
    private NativeAndSqlProof(){}
    private static void ck(String id,String label,boolean yes){
        if(!yes)throw new AssertionError(id+" "+label);System.out.println("PASS "+id+" "+label);
    }
    private static byte[] compress(CompoundTag n)throws IOException{
        var b=new ByteArrayOutputStream();NbtIo.writeCompressed(n,b);return b.toByteArray();
    }
    private static ListTag xyz(double... n){var l=new ListTag();for(double x:n)l.add(DoubleTag.valueOf(x));return l;}
    private static ListTag rot(float... n){var l=new ListTag();for(float x:n)l.add(FloatTag.valueOf(x));return l;}
    static CompoundTag baseShell(UUID owner){
        var n=new CompoundTag();n.putInt("DataVersion",3955);n.putUUID("UUID",owner);
        n.putString("Dimension","minecraft:overworld");n.put("Pos",xyz(0.5,64,2.5));n.put("Motion",xyz(0,0,0));
        n.put("Rotation",rot(0,0));n.putFloat("Health",20);n.putShort("Fire",(short)-20);n.putShort("Air",(short)300);
        n.putBoolean("OnGround",true);n.putInt("SelectedItemSlot",0);return n;
    }
    static CompoundTag doc(FreeQuote q){
        var n=baseShell(OWNER);
        var items=new ListTag();
        var iron=(CompoundTag)new ItemStack(Items.IRON_INGOT,5).save(reg);iron.putByte("Slot",(byte)0);items.add(iron);
        if(q!=null){
            var g=new ItemStack(Items.GOLD_INGOT,2);var tags=new CompoundTag();tags.put(ModernSavedWitness.MARK,ModernSavedWitness.mark(q));
            g.set(DataComponents.CUSTOM_DATA,CustomData.of(tags));
            var item=(CompoundTag)g.save(reg);item.putByte("Slot",(byte)q.slot());items.add(item);
        }
        n.put("Inventory",items);return n;
    }
    private static void change(CompoundTag n,int index,Consumer<CompoundTag> edit){edit.accept(n.getList("Inventory",Tag.TAG_COMPOUND).getCompound(index));}
    private static Path primary(){return save.resolve(OWNER+".dat");}
    private static Path backup(){return save.resolve(OWNER+".dat_old");}
    interface Action{void run()throws Exception;}
    private static boolean denies(Action task){
        try{task.run();return false;}catch(IOException|IllegalArgumentException expected){return true;}catch(Exception e){throw new IllegalStateException(e);}
    }
    private static void fixtureFiles(byte[] a,byte[] b)throws IOException{
        Files.write(primary(),a);Files.write(backup(),b);
    }
    private static ReceiptObserver.Seen seen(FreeQuote q){return ReceiptObserver.observe(endpoint,System.getenv(RD),save,q,reg);}
    private static Connection connect(String user,String env)throws SQLException{
        return Maria.verifiedTls("localhost:"+System.getenv("NEOW_PORT")+"/igs_slot_custody_qa",
            user,System.getenv(env),System.getenv("NEOW_CA")).getConnection();
    }
    private static void authorityAdmission(SlotReservationProof.Quote q)throws SQLException{
        try(var c=connect("slot_authority",AUTH);var s=c.prepareStatement("INSERT INTO igs_slot_authority_qa.slot_admission VALUES(?,UNHEX(?))")){
            s.setBytes(1,FreeQuote.id(q.attempt()));s.setString(2,FixtureOracle.binding(q));if(s.executeUpdate()!=1)throw new SQLException("admission count");
        }
    }
    private static void authorityObservation(FreeQuote q,ModernSavedWitness.Pair p)throws SQLException{
        try(var c=connect("slot_authority",AUTH);var s=c.prepareStatement("INSERT INTO igs_slot_authority_qa.slot_observation VALUES(?,UNHEX(?),UNHEX(?),UNHEX(?))")){
            s.setBytes(1,FreeQuote.id(q.attempt()));s.setString(2,q.binding());s.setString(3,p.canonical());s.setString(4,p.backup());
            if(s.executeUpdate()!=1)throw new SQLException("observation count");
        }
    }
    private static void fixtureSql(String sql)throws SQLException{
        try(var c=connect("slot_admin",DBA);var s=c.createStatement()){s.executeUpdate(sql);}
    }
    private static String counts()throws SQLException{
        try(var c=connect("slot_admin",DBA);var s=c.createStatement();var r=s.executeQuery(
            "SELECT (SELECT COUNT(*) FROM virtual_open_attempt),(SELECT SUM(quantity) FROM virtual_key_balance),"+
              "(SELECT COUNT(*) FROM vote_key_receipt),(SELECT COUNT(*) FROM slot_receipt),"+
              "(SELECT COUNT(*) FROM igs_slot_authority_qa.slot_receipt),(SELECT COUNT(*) FROM igs_slot_authority_qa.slot_observation)")){
            if(!r.next())throw new SQLException("Missing fixture counts");
            return r.getInt(1)+":"+r.getInt(2)+":"+r.getInt(3)+":"+r.getInt(4)+":"+r.getInt(5)+":"+r.getInt(6);
        }
    }
    private static SlotReservationProof writer(){
        return new SlotReservationProof(Maria.verifiedTls("localhost:"+System.getenv("NEOW_PORT")+"/igs_slot_custody_qa",
            "slot_recorder",System.getenv(REC),System.getenv("NEOW_CA")),REALM,EPOCH);
    }
    private static byte[] gzip(byte[] raw)throws IOException {
        var b=new ByteArrayOutputStream();try(var z=new GZIPOutputStream(b)){z.write(raw);}return b.toByteArray();
    }
    private static byte[] duplicate()throws IOException{
        var b=new ByteArrayOutputStream();try(var out=new DataOutputStream(b)){
            out.writeByte(10);out.writeUTF("");out.writeByte(3);out.writeUTF("DataVersion");out.writeInt(3955);
            out.writeByte(3);out.writeUTF("DataVersion");out.writeInt(3955);out.writeByte(0);
        }return gzip(b.toByteArray());
    }
    private static boolean refuses(FreeQuote q,byte[] old,Consumer<CompoundTag> mutation){
        return denies(()->{var n=doc(q);mutation.accept(n);ModernSavedWitness.inspect(compress(n),old,q,reg);});
    }
    private static CompoundTag custom(CompoundTag n){return n.getCompound("components").getCompound("minecraft:custom_data");}
    private static void nativeCases(FreeQuote q,byte[] pri,byte[] old)throws Exception{
        var accepted=ModernSavedWitness.read(save,q,reg);
        ck("N01","Java 21 exact NeoForge 21.1.250 patched ItemStack native origin and Minecraft data-version",
            Runtime.version().feature()==21&&SharedConstants.getCurrentVersion().getDataVersion().getVersion()==3955&&
            ItemStack.class.getProtectionDomain().getCodeSource().getLocation().toString().endsWith("neoforge-21.1.250-server.jar"));
        var reward=ModernSavedWitness.decode(pri).getList("Inventory",10).getCompound(1);
        ck("N02","native ItemStack.save uses true modern int count and byte Slot; immutable pair is distinct in canonical direction",
            accepted.canonical().equals(FreeQuote.sha(pri))&&accepted.backup().equals(q.base())&&reward.contains("count",Tag.TAG_INT)
            &&reward.contains("Slot",Tag.TAG_BYTE)&&reward.contains("components",Tag.TAG_COMPOUND));
        var n=reward.copy();n.remove("Slot");
        var i=ItemStack.parse(reg,n).orElseThrow();
        ck("N03","stock registry-aware native codec returns exact gold amount and CustomData component, with byte-exact NBT tags",
            i.getItem()==Items.GOLD_INGOT&&i.getCount()==2&&i.get(DataComponents.CUSTOM_DATA).copyTag().equals(custom(reward))
            &&n.equals(i.save(reg)));
        ck("N04","reverse direction and duplicate unchanged baseline both fail",
            denies(()->ModernSavedWitness.inspect(old,pri,q,reg))&&denies(()->ModernSavedWitness.inspect(old,old,q,reg)));
        ck("N05","legacy Forge 1.20.1 DataVersion and byte Count are separately refused",
            refuses(q,old,x->x.putInt("DataVersion",3465))&&refuses(q,old,x->change(x,1,t->{t.remove("count");t.putByte("Count",(byte)2);})));
        ck("N06","wrong and absent top-level owner are both refused",
            refuses(q,old,x->x.putUUID("UUID",ATTEMPT))&&refuses(q,old,x->x.remove("UUID")));
        ck("N07","wrong registered vanilla item and unknown registry ID are each refused",
            refuses(q,old,x->change(x,1,t->t.putString("id","minecraft:iron_ingot")))&&
            refuses(q,old,x->change(x,1,t->t.putString("id","igs:uncatalogued_item"))));
        ck("N08","wrong receipt binding, alternate generation, extra marker key, and Neo attachment metadata cannot bind",
            refuses(q,old,x->change(x,1,t->custom(t).getCompound(ModernSavedWitness.MARK).putString("binding","0".repeat(64))))&&
            refuses(q,old,x->change(x,1,t->custom(t).getCompound(ModernSavedWitness.MARK).putLong("generation",2)))&&
            refuses(q,old,x->change(x,1,t->custom(t).putString("foreign","not owned")))&&
            refuses(q,old,x->change(x,1,t->t.put("neoforge:attachments",new CompoundTag()))));
        ck("N09","base inventory same slots and counts required; no foreign modified held item can match",
            refuses(q,old,x->change(x,0,t->t.putInt("count",6))));
        ck("N10","duplicate/out-of-range slot, noncanonical ordering and incorrectly typed int count fail closed",
            refuses(q,old,x->change(x,1,t->t.putByte("Slot",(byte)0)))&&
            refuses(q,old,x->change(x,1,t->t.putByte("Slot",(byte)54)))&&
            refuses(q,old,x->change(x,1,t->t.putByte("count",(byte)2)))&&
            refuses(q,old,x->{var l=x.getList("Inventory",10);l.add(l.remove(0));}));
        ck("N11","duplicate root compound name refused before stock decoder can coalesce it",denies(()->ModernSavedWitness.decode(duplicate())));
        byte[] appended=Arrays.copyOf(pri,pri.length+old.length);System.arraycopy(old,0,appended,pri.length,old.length);
        byte[] corrupt=pri.clone();corrupt[corrupt.length-8]^=3;
        ck("N12","stock gzip single member/CRC/trailing byte checks reject concatenation, truncation, and CRC corruption",
            denies(()->ModernSavedWitness.decode(appended))&&denies(()->ModernSavedWitness.decode(Arrays.copyOf(pri,pri.length-1)))&&
            denies(()->ModernSavedWitness.decode(corrupt)));
        ck("N13","compressed and inflated bounds enforced before native parser",
            denies(()->ModernSavedWitness.decode(new byte[ModernSavedWitness.MAX_GZIP+1]))&&
            denies(()->ModernSavedWitness.decode(gzip(new byte[ModernSavedWitness.MAX_NBT+32]))));
        Files.delete(primary());Files.createSymbolicLink(primary(),backup());
        ck("N14","canonical symlink cannot impersonate a saved generation",denies(()->ModernSavedWitness.read(save,q,reg)));
        Files.delete(primary());Files.createLink(primary(),backup());
        ck("N15","one hard-linked inode cannot serve as two distinct save generations",denies(()->ModernSavedWitness.read(save,q,reg)));
        Files.delete(primary());Files.write(primary(),pri);
        ck("N16","bracketed exact observer did not alter either file",ModernSavedWitness.read(save,q,reg).equals(accepted)
            &&Arrays.equals(pri,Files.readAllBytes(primary()))&&Arrays.equals(old,Files.readAllBytes(backup())));
        ck("N17","registered native unrelated component and dropped alternative type are not silently accepted",
            refuses(q,old,x->change(x,1,t->t.getCompound("components").putBoolean("minecraft:unbreakable",true)))&&
            refuses(q,old,x->change(x,1,t->t.putString("components","wrong"))) &&
            refuses(q,old,x->change(x,1,t->t.getCompound("components").putString("minecraft:custom_data","wrong"))));
        ck("N18","empty/missing registered holder context gives no detached native proof",
            denies(()->ModernSavedWitness.inspect(pri,old,q,RegistryAccess.EMPTY))&&
            denies(()->ModernSavedWitness.inspect(pri,old,q,null)));
        ck("N19","foreign or missing non-inventory state is unsupported, not silently dropped",
            refuses(q,old,x->x.put("neoforge:attachments",new CompoundTag()))&&refuses(q,old,x->x.remove("Air")));
        ck("N20","non-inventory native vectors, dimensions and health must have exact valid types and finite values",
            refuses(q,old,x->x.put("Pos",xyz(Double.NaN,64,0)))&&refuses(q,old,x->x.put("Rotation",xyz(0,0)))&&
            refuses(q,old,x->x.putString("Dimension","minecraft:the_nether"))&&refuses(q,old,x->x.putFloat("Health",Float.POSITIVE_INFINITY)));
        ck("N21","individually well-formed native movement and selected hotbar state still cannot drift from the bound prior file",
            refuses(q,old,x->x.put("Pos",xyz(1.5,64,2.5)))&&refuses(q,old,x->x.putInt("SelectedItemSlot",2)));
        ck("N22","native data format refuses negative count, oversize stock stack, air, and disguised count of zero",
            refuses(q,old,x->change(x,1,t->t.putInt("count",-1)))&&refuses(q,old,x->change(x,1,t->t.putInt("count",65)))&&
            refuses(q,old,x->change(x,1,t->t.putString("id","minecraft:air")))&&refuses(q,old,x->change(x,1,t->t.putInt("count",0))));
        Files.delete(primary());Files.createLink(save.resolve("external-hard-link"),backup());Files.write(primary(),pri);
        ck("N23","separate unrelated hard link is refused even if canonical and backup have different inodes",
            denies(()->ModernSavedWitness.read(save,q,reg)));
        Files.delete(save.resolve("external-hard-link"));
    }
    private static void before(FreeQuote q,byte[] pri,byte[] old)throws Exception{
        fixtureFiles(pri,old);nativeCases(q,pri,old);
        var fixture=FixtureOracle.quote(OWNER,ATTEMPT,LEASE,SLOT,q.base());
        ck("D01","new exact Java21 observer quote uses byte-identical owner-handoff SQL binding schema",q.binding().equals(FixtureOracle.binding(fixture)));
        ck("D02","native pair alone without independent MariaDB admission must HOLD",seen(q).state()==HOLD);
        String owner=HexFormat.of().formatHex(FreeQuote.id(OWNER));
        fixtureSql("INSERT INTO virtual_key_balance(player,key_id,quantity) VALUES(UNHEX('"+owner+"'),'normal',1)");
        authorityAdmission(fixture);
        ck("D03","trusted existing fixture reserves one immutable free virtual hold",writer().reserve(fixture)==SlotReservationProof.Result.RESERVED_ONLY);
        ck("D04","mere SQL reservation without protected observation is still HOLD",seen(q).state()==HOLD);
        var p=ModernSavedWitness.read(save,q,reg);
        authorityObservation(q,p);
        ck("D05","verified TLS under SELECT-only account can identify independent exact protected native observation; not a claim",seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY);
        byte[] modified=pri.clone();modified[4]^=1; // valid alternative gzip MTIME; identical raw NBT content
        ck("D14","independent authority hashes raw member not just equivalent valid decoded native content",
            ModernSavedWitness.decode(modified).equals(ModernSavedWitness.decode(pri)));
        Files.write(primary(),modified);
        ck("D06","valid alternate save with exact item and UUID is withheld if native bytes differ from the independent SQL authority",
            ModernSavedWitness.read(save,q,reg).canonical().equals(FreeQuote.sha(modified))&&seen(q).state()==HOLD);
        Files.write(primary(),pri);
        var wrong=new FreeQuote(q.owner(),q.attempt(),UUID.fromString("40000000-0000-0000-0000-000000000121"),SLOT,q.base());
        ck("D07","same native item/count but wrong lease or binding is refused",seen(wrong).state()==HOLD);
        var s=ReceiptObserver.observe(new ReceiptObserver.LocalEndpoint("127.0.0.1",endpoint.port(),endpoint.ca()),System.getenv(RD),save,q,reg);
        ck("D08","verify-full TLS rejects loopback numeric host absent from server certificate SAN",s.state()==HOLD);
        var ca=Path.of(System.getenv("NEOW_WRONG_CA"));
        ck("D09","untrusted fixture CA cannot issue any observation",ReceiptObserver.observe(new ReceiptObserver.LocalEndpoint("localhost",endpoint.port(),ca),System.getenv(RD),save,q,reg).state()==HOLD);
        ck("D10","wrong SQL credential denied; healthy positive result returns same file hashes afterward",
            ReceiptObserver.observe(endpoint,"wrong-fixture-password",save,q,reg).state()==HOLD&&p.equals(seen(q).files()));
        try(var c=connect("slot_witness",RD);var st=c.createStatement()){
            boolean denied=false;try{st.executeUpdate("UPDATE slot_reservation SET amount=amount WHERE 1=0");}catch(SQLException x){denied=true;}
            ck("D11","actual independent SQL observer identity lacks even a no-op update privilege",denied);
        }
        fixtureSql("UPDATE igs_slot_authority_qa.gate_epoch SET active=0");
        ck("D12","disabled independent protected epoch refuses historically still present native bytes",seen(q).state()==HOLD);
        fixtureSql("UPDATE igs_slot_authority_qa.gate_epoch SET active=1");
        ck("D13","exact free protected observation with no terminal, no credit changes and no vote",counts().equals("1:1:0:0:0:1")&&p.equals(seen(q).files()));
    }
    private static void resume(FreeQuote q,byte[] pri,byte[] old)throws Exception{
        var fixture=FixtureOracle.quote(OWNER,ATTEMPT,LEASE,SLOT,q.base());
        var p=ModernSavedWitness.read(save,q,reg);
        ck("R01","fresh Java 21 after genuine MariaDB SIGKILL/restart retains exact protected observation but no terminal",seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY&&counts().equals("1:1:0:0:0:1"));
        fixtureSql("INSERT INTO slot_receipt SELECT * FROM igs_slot_authority_qa.slot_observation");
        ck("R02","one-sided terminal is held, not treated as completion or overwrite",seen(q).state()==HOLD&&counts().equals("1:1:0:1:0:1"));
        var bad="INSERT INTO igs_slot_authority_qa.slot_receipt SELECT attempt,binding,UNHEX(REPEAT('A1',32)),backup_bytes FROM igs_slot_authority_qa.slot_observation";
        boolean rejects=false;
        try{fixtureSql(bad);}catch(SQLIntegrityConstraintViolationException expected){rejects=true;}
        ck("R07","genuine MariaDB independent receipt FK refused conflicting raw terminal under normal fixture settings",rejects);
        try(var dba=connect("slot_admin",DBA);var fault=dba.createStatement()){
            // Controlled privileged corruption injection only on this synthetic fixture session.
            fault.execute("SET SESSION foreign_key_checks=0");fault.executeUpdate(bad);
        }
        ck("R08","malformed both-lane evidence from independently fault-injected storage is HOLD, never reconciled by observer",seen(q).state()==HOLD);
        fixtureSql("DELETE FROM igs_slot_authority_qa.slot_receipt");
        fixtureSql("DELETE FROM slot_receipt");
        ck("R03","current unchanged isolated owner writer separately records independently approved paired receipts",
            writer().record(new SlotReservationProof.Observed(fixture,p.canonical(),p.backup()))==SlotReservationProof.Result.EVIDENCE_RECORDED_ONLY);
        ck("R04","read-only observer recognizes exact paired history only after both terminal rows and matching protected receipt",seen(q).state()==EXACT_PAIRED_HISTORY_ONLY);
        ck("R05","independent owner writer replay remains history-only and doesn't create other effects",
            writer().record(new SlotReservationProof.Observed(fixture,p.canonical(),p.backup()))==SlotReservationProof.Result.EXACT_HISTORY_ONLY
            &&counts().equals("1:1:0:1:1:1"));
        ck("R06","observer never changes exact filesystem save copy or alternate bytes",
            Arrays.equals(Files.readAllBytes(primary()),pri)&&Arrays.equals(Files.readAllBytes(backup()),old)&&p.equals(seen(q).files()));
    }
    private static void verify(FreeQuote q,byte[] pri,byte[] old)throws Exception{
        var p=ModernSavedWitness.read(save,q,reg);var result=seen(q);
        ck("V01","second genuine MariaDB crash/restart recovers same exact paired historical evidence in fresh Java 21",result.state()==EXACT_PAIRED_HISTORY_ONLY&&p.equals(result.files()));
        ck("V02","after two independent restarts still one immutable reservation, one protected observation, paired receipts, no added key or vote",
            counts().equals("1:1:0:1:1:1")&&Arrays.equals(Files.readAllBytes(primary()),pri)&&Arrays.equals(Files.readAllBytes(backup()),old));
    }
    public static void main(String[] a)throws Exception{
        // Detached test linkage only; no game launch or world.
        LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        reg=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        save=Path.of(a[1]);endpoint=new ReceiptObserver.LocalEndpoint("localhost",Integer.parseInt(System.getenv("NEOW_PORT")),Path.of(System.getenv("NEOW_CA")));
        var old=compress(doc(null));var q=new FreeQuote(OWNER,ATTEMPT,LEASE,SLOT,FreeQuote.sha(old));var pri=compress(doc(q));
        switch(a[0]){
            case "before"->before(q,pri,old);
            case "resume"->resume(q,pri,old);
            case "verify"->verify(q,pri,old);
            default->throw new IllegalArgumentException("Only private proof phase");
        }
    }
}
