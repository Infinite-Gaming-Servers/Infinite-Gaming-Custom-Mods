package dev.igs.crates.forgewitness;

import dev.igs.recovery.*;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.GZIPOutputStream;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static dev.igs.crates.forgewitness.ReceiptObserver.State.*;

public final class NativeAndSqlProof {
    // Publicly synthetic QA UUIDs, no live player or account.
    private static final UUID OWNER=UUID.fromString("10000000-0000-0000-0000-000000000019"),
        ATTEMPT=UUID.fromString("20000000-0000-0000-0000-000000000019"),LEASE=UUID.fromString("30000000-0000-0000-0000-000000000019");
    private static final String REALM=FreeQuote.REALM,EPOCH=FreeQuote.EPOCH;
    private static final int SLOT=4;
    private static Path save;
    private static ReceiptObserver.LocalEndpoint endpoint;
    private static final String RD="F119_READ", DBA="F119_DBA", REC="F119_RECORD", AUTH="F119_AUTH";
    private NativeAndSqlProof(){}
    private static void ck(String id,String label,boolean yes){
        if(!yes)throw new AssertionError(id+" "+label);System.out.println("PASS "+id+" "+label);
    }
    private static byte[] compress(CompoundTag n)throws IOException{
        var b=new ByteArrayOutputStream();NbtIo.writeCompressed(n,b);return b.toByteArray();
    }
    static CompoundTag doc(FreeQuote q){
        var n=new CompoundTag();n.putInt("DataVersion",3120);n.putUUID("UUID",OWNER);
        n.putLong("fixture_clock",10L);
        var items=new ListTag();var iron=new ItemStack(Items.IRON_INGOT,5).save(new CompoundTag());iron.putByte("Slot",(byte)0);items.add(iron);
        if(q!=null){
            var g=new ItemStack(Items.GOLD_INGOT,2);g.getOrCreateTag().put(LegacySavedWitness.MARK,LegacySavedWitness.mark(q));
            var item=g.save(new CompoundTag());item.putByte("Slot",(byte)q.slot());items.add(item);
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
    private static ReceiptObserver.Seen seen(FreeQuote q){return ReceiptObserver.observe(endpoint,System.getenv(RD),save,q);}
    private static Connection connect(String user,String env)throws SQLException{
        return Maria.verifiedTls("localhost:"+System.getenv("F119_PORT")+"/igs_slot_custody_qa",
            user,System.getenv(env),System.getenv("F119_CA")).getConnection();
    }
    private static void authorityAdmission(SlotReservationProof.Quote q)throws SQLException{
        try(var c=connect("slot_authority",AUTH);var s=c.prepareStatement("INSERT INTO igs_slot_authority_qa.slot_admission VALUES(?,UNHEX(?))")){
            s.setBytes(1,FreeQuote.id(q.attempt()));s.setString(2,FixtureOracle.binding(q));if(s.executeUpdate()!=1)throw new SQLException("admission count");
        }
    }
    private static void authorityObservation(FreeQuote q,LegacySavedWitness.Pair p)throws SQLException{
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
        return new SlotReservationProof(Maria.verifiedTls("localhost:"+System.getenv("F119_PORT")+"/igs_slot_custody_qa",
            "slot_recorder",System.getenv(REC),System.getenv("F119_CA")),REALM,EPOCH);
    }
    private static byte[] gzip(byte[] raw)throws IOException {
        var b=new ByteArrayOutputStream();try(var z=new GZIPOutputStream(b)){z.write(raw);}return b.toByteArray();
    }
    private static byte[] duplicate()throws IOException{
        var b=new ByteArrayOutputStream();try(var out=new DataOutputStream(b)){
            out.writeByte(10);out.writeUTF("");out.writeByte(3);out.writeUTF("DataVersion");out.writeInt(3120);
            out.writeByte(3);out.writeUTF("DataVersion");out.writeInt(3120);out.writeByte(0);
        }return gzip(b.toByteArray());
    }
    private static void nativeCases(FreeQuote q,byte[] pri,byte[] old)throws Exception{
        var accepted=LegacySavedWitness.read(save,q);
        ck("N01","exact official Java 17 Minecraft 1.19.2 SRG native ItemStack origin/DataVersion",
            Runtime.version().feature()==17&&SharedConstants.getCurrentVersion().getDataVersion().getVersion()==3120&&
            ItemStack.class.getProtectionDomain().getCodeSource().getLocation().toString().endsWith("server-1.19.2-20220805.130853-srg.jar"));
        ck("N02","actual native ItemStack.save produces legacy byte Count and same native tag; exact distinct canonical and old saved hashes",
            accepted.canonical().equals(FreeQuote.sha(pri))&&accepted.backup().equals(q.base())&&
            LegacySavedWitness.decode(pri).getList("Inventory",10).getCompound(1).contains("Count",1));
        ck("N03","detached native tag and amount are decoded by actual ItemStack, not only a marker string",
            ItemStack.of(LegacySavedWitness.decode(pri).getList("Inventory",10).getCompound(1)).getCount()==2);
        ck("N04","reverse direction and duplicate unchanged baseline fail",denies(()->LegacySavedWitness.inspect(old,pri,q))&&
            denies(()->LegacySavedWitness.inspect(old,old,q)));
        var x=doc(q);x.putInt("DataVersion",3465);
        var b=compress(x);
        ck("N05","independent Forge 1.20.1 data-version and modern int item count are refused",
            denies(()->LegacySavedWitness.inspect(b,old,q))&&denies(()->{
                var modern=doc(q);change(modern,1,n->{n.remove("Count");n.putInt("count",2);});LegacySavedWitness.inspect(compress(modern),old,q);
            }));
        ck("N06","wrong owner UUID marker and absent top-level owner are refused",denies(()->{
            var a=doc(q);a.putUUID("UUID",ATTEMPT);LegacySavedWitness.inspect(compress(a),old,q);
        })&&denies(()->{var a=doc(q);a.remove("UUID");LegacySavedWitness.inspect(compress(a),old,q);}));
        ck("N07","wrong actual reward ID and wrong marker are each refused",denies(()->{
            var a=doc(q);change(a,1,n->n.putString("id","minecraft:iron_ingot"));LegacySavedWitness.inspect(compress(a),old,q);
        })&&denies(()->{
            var a=doc(q);change(a,1,n->n.getCompound("tag").getCompound(LegacySavedWitness.MARK).putString("binding","0".repeat(64)));
            LegacySavedWitness.inspect(compress(a),old,q);
        }));
        ck("N08","extra Forge capability or item tag and alternate generation fail closed",denies(()->{
            var a=doc(q);change(a,1,n->n.put("ForgeCaps",new CompoundTag()));LegacySavedWitness.inspect(compress(a),old,q);
        })&&denies(()->{
            var a=doc(q);change(a,1,n->n.getCompound("tag").getCompound(LegacySavedWitness.MARK).putLong("generation",2));
            LegacySavedWitness.inspect(compress(a),old,q);
        }));
        ck("N09","base inventory must match unchanged exact stock count set",denies(()->{
            var a=doc(q);change(a,0,n->n.putByte("Count",(byte)6));LegacySavedWitness.inspect(compress(a),old,q);
        }));
        ck("N10","duplicate slot, out-of-range slot and wrong count type fail closed",denies(()->{
            var a=doc(q);change(a,1,n->n.putByte("Slot",(byte)0));LegacySavedWitness.inspect(compress(a),old,q);
        })&&denies(()->{
            var a=doc(q);change(a,1,n->n.putByte("Slot",(byte)54));LegacySavedWitness.inspect(compress(a),old,q);
        })&&denies(()->{
            var a=doc(q);change(a,1,n->n.putInt("Count",2));LegacySavedWitness.inspect(compress(a),old,q);
        }));
        ck("N11","bounds reject malformed compound duplicate decoded by native defaults without exposing any state",denies(()->LegacySavedWitness.decode(duplicate())));
        byte[] appended=Arrays.copyOf(pri,pri.length+old.length);System.arraycopy(old,0,appended,pri.length,old.length);
        byte[] corrupt=pri.clone();corrupt[corrupt.length-8]^=3;
        ck("N12","stock gzip single member/CRC/trailing byte checks reject concatenation, truncation, and CRC corruption",
            denies(()->LegacySavedWitness.decode(appended))&&denies(()->LegacySavedWitness.decode(Arrays.copyOf(pri,pri.length-1)))&&denies(()->LegacySavedWitness.decode(corrupt)));
        ck("N13","oversized compressed and inflated byte counts fail closed",denies(()->LegacySavedWitness.decode(new byte[LegacySavedWitness.MAX_GZIP+1]))
            &&denies(()->LegacySavedWitness.decode(gzip(new byte[LegacySavedWitness.MAX_NBT+32]))));
        Files.delete(primary());Files.createSymbolicLink(primary(),backup());
        ck("N14","primary symlink cannot impersonate canonical or read the old file as primary",denies(()->LegacySavedWitness.read(save,q)));
        Files.delete(primary());Files.createLink(primary(),backup());
        ck("N15","same inode hard link cannot serve as two native generations",denies(()->LegacySavedWitness.read(save,q)));
        Files.delete(primary());Files.write(primary(),pri);
        ck("N16","observer did not alter restored exact bracketed file copies",LegacySavedWitness.read(save,q).equals(accepted)
            &&Arrays.equals(pri,Files.readAllBytes(primary()))&&Arrays.equals(old,Files.readAllBytes(backup())));
    }
    private static void before(FreeQuote q,byte[] pri,byte[] old)throws Exception{
        fixtureFiles(pri,old);nativeCases(q,pri,old);
        var fixture=FixtureOracle.quote(OWNER,ATTEMPT,LEASE,SLOT,q.base());
        ck("D01","new exact Java17 observer quote uses byte-identical owner-handoff SQL binding schema",q.binding().equals(FixtureOracle.binding(fixture)));
        ck("D02","native pair alone without independent MariaDB admission must HOLD",seen(q).state()==HOLD);
        String owner=HexFormat.of().formatHex(FreeQuote.id(OWNER));
        fixtureSql("INSERT INTO virtual_key_balance(player,key_id,quantity) VALUES(UNHEX('"+owner+"'),'normal',1)");
        authorityAdmission(fixture);
        ck("D03","trusted existing fixture reserves one immutable free virtual hold",writer().reserve(fixture)==SlotReservationProof.Result.RESERVED_ONLY);
        ck("D04","mere SQL reservation without protected observation is still HOLD",seen(q).state()==HOLD);
        var p=LegacySavedWitness.read(save,q);
        authorityObservation(q,p);
        ck("D05","verified TLS under SELECT-only account can identify independent exact protected native observation; not a claim",seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY);
        var change=doc(q);change.putLong("fixture_clock",11L);byte[] modified=compress(change);
        Files.write(primary(),modified);
        ck("D06","valid alternate save with exact item and UUID is withheld if native bytes differ from the independent SQL authority",
            LegacySavedWitness.read(save,q).canonical().equals(FreeQuote.sha(modified))&&seen(q).state()==HOLD);
        Files.write(primary(),pri);
        var wrong=new FreeQuote(q.owner(),q.attempt(),UUID.fromString("40000000-0000-0000-0000-000000000019"),SLOT,q.base());
        ck("D07","same native item/count but wrong lease or binding is refused",seen(wrong).state()==HOLD);
        var s=ReceiptObserver.observe(new ReceiptObserver.LocalEndpoint("127.0.0.1",endpoint.port(),endpoint.ca()),System.getenv(RD),save,q);
        ck("D08","verify-full TLS rejects loopback numeric host absent from server certificate SAN",s.state()==HOLD);
        var ca=Path.of(System.getenv("F119_WRONG_CA"));
        ck("D09","untrusted fixture CA cannot issue any observation",ReceiptObserver.observe(new ReceiptObserver.LocalEndpoint("localhost",endpoint.port(),ca),System.getenv(RD),save,q).state()==HOLD);
        ck("D10","wrong SQL credential denied; healthy positive result returns same file hashes afterward",
            ReceiptObserver.observe(endpoint,"wrong-fixture-password",save,q).state()==HOLD&&p.equals(seen(q).files()));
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
        var p=LegacySavedWitness.read(save,q);
        ck("R01","fresh Java 17 after genuine MariaDB SIGKILL/restart retains exact protected observation but no terminal",seen(q).state()==EXACT_PROTECTED_OBSERVATION_ONLY&&counts().equals("1:1:0:0:0:1"));
        fixtureSql("INSERT INTO slot_receipt SELECT * FROM igs_slot_authority_qa.slot_observation");
        ck("R02","one-sided terminal is held, not treated as completion or overwrite",seen(q).state()==HOLD&&counts().equals("1:1:0:1:0:1"));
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
        var p=LegacySavedWitness.read(save,q);var result=seen(q);
        ck("V01","second genuine MariaDB crash/restart recovers same exact paired historical evidence in fresh Java 17",result.state()==EXACT_PAIRED_HISTORY_ONLY&&p.equals(result.files()));
        ck("V02","after two independent restarts still one immutable reservation, one protected observation, paired receipts, no added key or vote",
            counts().equals("1:1:0:1:1:1")&&Arrays.equals(Files.readAllBytes(primary()),pri)&&Arrays.equals(Files.readAllBytes(backup()),old));
    }
    public static void main(String[] a)throws Exception{
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        save=Path.of(a[1]);endpoint=new ReceiptObserver.LocalEndpoint("localhost",Integer.parseInt(System.getenv("F119_PORT")),Path.of(System.getenv("F119_CA")));
        var old=compress(doc(null));var q=new FreeQuote(OWNER,ATTEMPT,LEASE,SLOT,FreeQuote.sha(old));var pri=compress(doc(q));
        switch(a[0]){
            case "before"->before(q,pri,old);
            case "resume"->resume(q,pri,old);
            case "verify"->verify(q,pri,old);
            default->throw new IllegalArgumentException("Only private proof phase");
        }
    }
}
