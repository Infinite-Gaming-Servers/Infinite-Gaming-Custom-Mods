package dev.igs.recovery;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import javax.sql.DataSource;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import dev.igs.crates.forgewitness.LegacyPaidWitness;
import dev.igs.crates.forgewitness.LegacyPaidWitness.Bound;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.MixedCustodyProof.Result.*;
import static dev.igs.recovery.WeightedPolicy.*;

/** Detached fixture independently owns all canonical file writes and database test roles. */
public final class Forge119PaidIssuedProof {
    private static final UUID OWNER=new UUID(0x437261746573119L,119),KEY=new UUID(0x4c6567616379119L,3);
    private static final UUID PAID=new UUID(0x466f726765L,1),ISSUED=new UUID(0x466f726765L,2);
    private static final long DAY=Instant.parse("2026-03-08T05:00:00Z").getEpochSecond();
    private static final String ADM="slot_admin",AUT="slot_authority",REC="slot_recorder",RD="slot_witness",ISS="key_issuer";
    private static final String[] CREDS={"F119_DBA","F119_AUTH","F119_RECORD","F119_READ","F119_ISSUER"};
    private static final String HOLDING="EXACT_SCOPED_OBSERVATION_ONLY",PAIRED="EXACT_PAIRED_HISTORY_ONLY",HELD="HOLD";
    private static final long[] clock={DAY+1};
    private static Path root,paid,issued;
    private static Catalog catalog;
    private static int draws;
    private Forge119PaidIssuedProof(){}
    private static void ck(String n,String text,boolean yes){if(!yes)throw new AssertionError(n+" "+text);System.out.println("PASS "+n+" "+text);}
    private static DataSource db(String user,String host,String ca){
        int i=List.of(ADM,AUT,REC,RD,ISS).indexOf(user);
        return Maria.verifiedTls(host+":"+System.getenv("F119_PORT")+"/"+(ISS.equals(user)?AUTHORITIES:LAB),user,System.getenv(CREDS[i]),System.getenv(ca));
    }
    private static Connection connect(String u)throws SQLException{return db(u,"localhost","F119_CA").getConnection();}
    private static MixedCustodyProof engine(){return new MixedCustodyProof(db(REC,"localhost","F119_CA"),()->clock[0]);}
    private static final Draw DRAW=()->{draws++;return 0d;};
    private static final Draw NEVER=()->{throw new AssertionError("A completed, ineligible or previously planned opening rerolled");};
    private static byte[] bytes(CompoundTag n)throws IOException{
        var b=new ByteArrayOutputStream();NbtIo.writeCompressed(n,b);return b.toByteArray();
    }
    private static CompoundTag load(byte[] a)throws IOException {return NbtIo.readCompressed(new ByteArrayInputStream(a));}
    private static ItemStack key(UUID owner,UUID serial){
        var p=new ItemStack(Items.TRIPWIRE_HOOK,1);
        p.getOrCreateTag().put(LegacyPaidWitness.KEY,LegacyPaidWitness.key(owner,serial));return p;
    }
    private static CompoundTag entry(int n,ItemStack s){
        var e=s.save(new CompoundTag());e.putByte("Slot",(byte)n);return e;
    }
    private static CompoundTag base(){
        var doc=new CompoundTag();doc.putInt("DataVersion",3120);doc.putUUID("UUID",OWNER);doc.putLong("fixture_generation",1);
        var l=new ListTag();l.add(entry(0,new ItemStack(Items.IRON_INGOT,8)));l.add(entry(3,key(OWNER,KEY)));l.add(entry(5,new ItemStack(Items.APPLE,4)));
        doc.put("Inventory",l);return doc;
    }
    private static CompoundTag result(CompoundTag before,Quote q){
        var doc=before.copy();
        var inv=doc.getList("Inventory",Tag.TAG_COMPOUND);
        var after=new ListTag();
        for(int i=0;i<inv.size();i++){
            var n=inv.getCompound(i);int slot=Byte.toUnsignedInt(n.getByte("Slot"));
            if(q.mode()==Mode.ISSUED_KEY&&slot==KEY_SLOT)continue;
            if(q.mode()==Mode.ITEM_COST&&slot==ITEM_SLOT){
                int remaining=q.count()-TAKE;
                if(remaining>0)after.add(entry(ITEM_SLOT,new ItemStack(Items.IRON_INGOT,remaining)));
            }else after.add(n.copy());
        }
        var item=switch(q.item()){
            case "minecraft:gold_ingot"->Items.GOLD_INGOT;
            case "minecraft:diamond"->Items.DIAMOND;
            case "minecraft:emerald"->Items.EMERALD;
            default->throw new IllegalArgumentException("Unexpected reviewed native reward");
        };
        var r=new ItemStack(item,q.reward());r.getOrCreateTag().put(LegacyPaidWitness.MARK,LegacyPaidWitness.mark(bound(q)));
        after.add(entry(q.award(),r));doc.put("Inventory",after);return doc;
    }
    private static Bound bound(Quote q){
        return new Bound(q.owner(),q.attempt(),q.prior(),q.serial(),LegacyPaidWitness.Mode.valueOf(q.mode().name()),q.generation(),
            q.award(),q.count(),q.item(),q.reward(),q.base(),q.other(),q.binding());
    }
    private static Quote draft(Mode kind,UUID a,UUID prior,UUID serial,byte[] old)throws IOException{
        return new Quote(OWNER,a,new UUID(0x4c65617365L,a.getLeastSignificantBits()),kind,prior==null?1:2,prior,serial,
            kind==Mode.ITEM_COST?2:6,kind==Mode.ITEM_COST?8:1,sha(old),LegacyPaidWitness.other(old,OWNER,LegacyPaidWitness.Mode.valueOf(kind.name()),kind==Mode.ITEM_COST?2:6),null);
    }
    private static Bound transplant(Bound q,byte[] old)throws IOException{
        return new Bound(q.owner(),q.attempt(),q.prior(),q.serial(),q.mode(),q.generation(),q.award(),q.count(),q.item(),q.quantity(),
            sha(old),LegacyPaidWitness.other(old,OWNER,q.mode(),q.award()),q.binding());
    }
    private static void emit(Path place,byte[] primary,byte[] former)throws IOException{
        Files.createDirectories(place);
        emit(place.resolve(OWNER+".dat"),primary);emit(place.resolve(OWNER+".dat_old"),former);
        try(var d=FileChannel.open(place,StandardOpenOption.READ)){d.force(true);}
    }
    private static void emit(Path target,byte[] exact)throws IOException {
        Files.write(target,exact);
        try(var f=FileChannel.open(target,StandardOpenOption.WRITE)){f.force(true);}
    }
    private static CompoundTag slot(CompoundTag n,int slot){
        var x=n.getList("Inventory",Tag.TAG_COMPOUND);
        for(int i=0;i<x.size();i++)if(Byte.toUnsignedInt(x.getCompound(i).getByte("Slot"))==slot)return x.getCompound(i);
        throw new IllegalArgumentException("No native slot");
    }
    private static byte[] variant(byte[] in,Consumer<CompoundTag> edit)throws IOException{
        var n=load(in);edit.accept(n);return bytes(n);
    }
    private interface Run{void go()throws Exception;}
    private static boolean denied(Run x){
        try{x.go();return false;}catch(IOException|IllegalArgumentException right){return true;}catch(Exception x2){throw new IllegalStateException(x2);}
    }
    private static boolean deniedDb(Run x,int c){
        try{x.go();return false;}catch(SQLException right){return right.getErrorCode()==c;}catch(Exception x2){throw new IllegalStateException(x2);}
    }
    private static boolean refusesPost(Bound q,byte[] now,byte[] base,Consumer<CompoundTag> edit)throws Exception{
        byte[] bad=variant(now,edit);return denied(()->LegacyPaidWitness.inspect(bad,base,q));
    }
    private static boolean refusesBase(Bound q,byte[] now,byte[] base,Consumer<CompoundTag> edit)throws Exception{
        byte[] bad=variant(base,edit);
        try{
            var adjusted=transplant(q,bad);
            return !LegacyPaidWitness.before(bad,adjusted)&&denied(()->LegacyPaidWitness.inspect(now,bad,adjusted));
        }catch(IOException nativeRejected){return true;}
    }
    private static LegacyPaidWitness.Pair observation(Path dir,Quote q)throws Exception{return LegacyPaidWitness.read(dir,bound(q));}
    private static Observation proof(Path dir,Quote q)throws Exception{
        var p=observation(dir,q);return new Observation(q,p.canonical(),p.backup());
    }
    private static void seed()throws SQLException{
        try(var c=connect(AUT);var a=c.prepareStatement("INSERT INTO "+AUTH+"weight_catalog VALUES(1,UNHEX(?))");
            var u=c.prepareStatement("INSERT INTO "+AUTH+"weight_identity VALUES(?,'member')")){
            a.setString(1,catalog.digest());if(a.executeUpdate()!=1)throw new SQLException("review");
            u.setBytes(1,id(OWNER));if(u.executeUpdate()!=1)throw new SQLException("identity grants");
        }
    }
    private static void issue(String role,UUID owner,String epoch,int slot)throws SQLException{
        try(var c=connect(role);var a=c.prepareStatement("INSERT INTO "+AUTH+"mixed_issuer VALUES(?,?,?,?,?,?,?,?,?)")){
            a.setBytes(1,id(KEY));a.setBytes(2,id(owner));a.setString(3,REALM);a.setString(4,epoch);a.setInt(5,slot);
            a.setString(6,CATEGORY);a.setString(7,CARRIER);a.setString(8,FORMAT);a.setString(9,ORIGIN);
            if(a.executeUpdate()!=1)throw new SQLException("issuer");
        }
    }
    private static void admit(Quote q)throws SQLException{
        try(var c=connect(AUT);var p=c.prepareStatement("INSERT INTO "+PRE+" VALUES(?,UNHEX(?))")){
            p.setBytes(1,id(q.attempt()));p.setString(2,q.binding());if(p.executeUpdate()!=1)throw new SQLException("admission");
        }
    }
    private static void protect(Observation o)throws SQLException{
        try(var c=connect(AUT);var p=c.prepareStatement("INSERT INTO "+OBS+" VALUES(?,UNHEX(?),UNHEX(?),UNHEX(?))")){
            p.setBytes(1,id(o.quote().attempt()));p.setString(2,o.quote().binding());p.setString(3,o.primary());p.setString(4,o.backup());
            if(p.executeUpdate()!=1)throw new SQLException("protected observation");
        }
    }
    private static void sql(String command)throws SQLException{try(var c=connect(ADM);var s=c.createStatement()){s.executeUpdate(command);}}
    private static String counts()throws SQLException{
        try(var c=connect(RD);var s=c.createStatement();var r=s.executeQuery(
            "SELECT (SELECT COUNT(*) FROM weighted_plan),(SELECT COUNT(*) FROM "+INTENT+"),(SELECT COUNT(*) FROM "+OBS+"),"+
            "(SELECT COUNT(*) FROM "+GAME+"),(SELECT COUNT(*) FROM "+MIRROR+"),(SELECT COUNT(*) FROM virtual_key_balance),"+
            "(SELECT COUNT(*) FROM vote_key_receipt),(SELECT COUNT(*) FROM virtual_open_attempt)")){
            if(!r.next())throw new SQLException("missing counts");
            var j=new StringJoiner(":");for(int i=1;i<=8;i++)j.add(r.getString(i));return j.toString();
        }
    }
    private record Row(String binding,String primary,String old,long finished,long daily){}
    private static Row row(Connection c,String tbl,Quote q)throws SQLException {
        try(var p=c.prepareStatement("SELECT LOWER(HEX(binding)),LOWER(HEX(primary_bytes)),LOWER(HEX(backup_bytes)),"
                +(tbl.equals(OBS)?"-1,-1":"finished,daily_until")+" FROM "+tbl+" WHERE attempt=?")){
            p.setBytes(1,id(q.attempt()));
            try(var r=p.executeQuery()){return r.next()?new Row(r.getString(1),r.getString(2),r.getString(3),r.getLong(4),r.getLong(5)):null;}
        }
    }
    private static Quote stored(UUID a)throws SQLException {try(var c=connect(RD)){return Objects.requireNonNull(MixedCustodyProof.read(c,a,"attempt"));}}
    private static String seen(Path dir,Quote q,DataSource evidence){
        try{
            var n=observation(dir,q);
            try(var c=evidence.getConnection()){
                try(var s=c.createStatement();var r=s.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")){
                    if(!r.next()||r.getString(2).isBlank())return HELD;
                }
                c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);c.setReadOnly(true);c.setAutoCommit(false);
                try(var z=c.createStatement()){z.execute("START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY");}
                try{
                    try(var z=c.createStatement();var r=z.executeQuery("SELECT DATABASE(),CURRENT_USER(),@@SESSION.foreign_key_checks,"
                        +"@@GLOBAL.innodb_flush_log_at_trx_commit,@@GLOBAL.require_secure_transport,a.realm,b.epoch,g.realm,g.epoch,g.active "
                        +"FROM crate_realm a JOIN crate_world_epoch b USING(singleton) JOIN "+AUTH+"gate_epoch g USING(singleton) WHERE a.singleton=1")){
                        if(!r.next()||!(LAB.equals(r.getString(1))&&(RD+"@127.0.0.1").equals(r.getString(2))
                          &&r.getInt(3)==1&&r.getInt(4)==1&&r.getInt(5)==1&&REALM.equals(r.getString(6))&&EPOCH.equals(r.getString(7))
                          &&REALM.equals(r.getString(8))&&EPOCH.equals(r.getString(9))&&r.getInt(10)==1))return HELD;
                    }
                    try(var p=c.prepareStatement("SELECT LOWER(HEX(i.binding)),LOWER(HEX(w.scope_hash)),LOWER(HEX(a.binding)),i.epoch, i.mode,"
                       +"i.serial,k.carrier,k.wire_format,k.origin,k.category,k.owner,k.realm,k.epoch,k.key_slot FROM "+INTENT
                       +" i JOIN weighted_plan w USING(attempt,binding) JOIN "+PRE+" a USING(attempt,binding)"
                       +" LEFT JOIN "+AUTH+"mixed_issuer k ON k.serial=i.serial WHERE i.attempt=?")){
                        p.setBytes(1,id(q.attempt()));
                        try(var r=p.executeQuery()){
                            if(!r.next()||!q.binding().equals(r.getString(1))||!q.scopeHash().equals(r.getString(2))
                                ||!q.binding().equals(r.getString(3))||!EPOCH.equals(r.getString(4))||!q.mode().name().equals(r.getString(5))
                                ||!Arrays.equals(id(q.serial()),r.getBytes(6)))return HELD;
                            if(q.mode()==Mode.ISSUED_KEY&&!(CARRIER.equals(r.getString(7))&&FORMAT.equals(r.getString(8))&&ORIGIN.equals(r.getString(9))
                                &&CATEGORY.equals(r.getString(10))&&Arrays.equals(id(q.owner()),r.getBytes(11))&&REALM.equals(r.getString(12))
                                &&EPOCH.equals(r.getString(13))&&r.getInt(14)==KEY_SLOT))return HELD;
                        }
                    }
                    if(!new Row(q.binding(),n.canonical(),n.backup(),-1,-1).equals(row(c,OBS,q)))return HELD;
                    if(!n.equals(observation(dir,q)))return HELD;
                    var x=row(c,GAME,q);var y=row(c,MIRROR,q);
                    if(x==null&&y==null)return HOLDING;
                    return x!=null&&x.equals(y)&&q.binding().equals(x.binding())&&n.canonical().equals(x.primary())&&n.backup().equals(x.old())
                        &&x.finished()>=q.pin().chosen()&&x.daily()==q.pin().daily().next(x.finished())?PAIRED:HELD;
                }finally{c.rollback();}
            }
        }catch(Exception safe){return HELD;}
    }
    private static String seen(Path d,Quote q){return seen(d,q,db(RD,"localhost","F119_CA"));}
    private static void nativePaid(Quote q,byte[] now,byte[] old)throws Exception{
        var b=bound(q);
        ck("N01","actual official Minecraft 1.19.2 Java17 SRG stock NBT and native byte Count codec",
           Runtime.version().feature()==17&&SharedConstants.getCurrentVersion().getDataVersion().getVersion()==3120
           &&ItemStack.class.getProtectionDomain().getCodeSource().getLocation().toString().endsWith("server-1.19.2-20220805.130853-srg.jar")
           &&slot(load(now),ITEM_SLOT).contains("Count",Tag.TAG_BYTE));
        ck("N02","exact one legacy stock image consumes 3 plain iron and adds pinned native gold while original hook and unrelated stock remain",
            LegacyPaidWitness.before(old,b)&&LegacyPaidWitness.inspect(now,old,b).canonical().equals(sha(now))
            &&ItemStack.of(slot(load(now),0)).getCount()==5&&ItemStack.of(slot(load(now),2)).getItem()==Items.GOLD_INGOT
            &&ItemStack.of(slot(load(now),2)).getCount()==2&&slot(load(now),3).equals(slot(load(old),3))&&slot(load(now),5).equals(slot(load(old),5)));
        ck("N03","retained debit, excess debit, swapped generation and unrelated stock drift refused",
            refusesPost(b,now,old,n->slot(n,0).putByte("Count",(byte)8))
            &&refusesPost(b,now,old,n->slot(n,0).putByte("Count",(byte)4))
            &&refusesPost(b,now,old,n->slot(n,5).putByte("Count",(byte)5))
            &&denied(()->LegacyPaidWitness.inspect(old,now,b)));
        ck("N04","wrong-type Count, forged ForgeCaps and decorated price refused by official strict legacy shape",
            refusesPost(b,now,old,n->slot(n,2).putInt("Count",2))
            &&refusesPost(b,now,old,n->slot(n,2).put("ForgeCaps",new CompoundTag()))
            &&refusesBase(b,now,old,n->{var decorated=new CompoundTag();decorated.putString("foo","bar");slot(n,0).put("tag",decorated);}));
        ck("N05","wrong target version, owner, exact marker or unrelated player NBT section refused",
            refusesPost(b,now,old,n->n.putInt("DataVersion",3955))
            &&refusesPost(b,now,old,n->n.putUUID("UUID",PAID))
            &&refusesPost(b,now,old,n->slot(n,2).getCompound("tag").getCompound(LegacyPaidWitness.MARK).putLong("generation",2))
            &&refusesPost(b,now,old,n->n.putLong("fixture_generation",2)));
        ck("N06","unknown native registry id and absolute size/shape wrong files not interpreted as an award",
            refusesPost(b,now,old,n->slot(n,2).putString("id","minecraft:unsupported_fixture"))
            &&denied(()->LegacyPaidWitness.inspect(Arrays.copyOf(now,now.length-1),old,b)));
    }
    private static void nativeIssued(Quote q,byte[] now,byte[] old)throws Exception{
        var b=bound(q);var previous=load(old);var output=load(now);
        ck("N07","issued legacy key is exact native tripwire hook with byte Count exactly one; prior paid reward survives native capture",
            LegacyPaidWitness.before(old,b)&&LegacyPaidWitness.inspect(now,old,b).backup().equals(sha(old))
            &&ItemStack.of(slot(previous,3)).getItem()==Items.TRIPWIRE_HOOK&&slot(previous,3).getByte("Count")==1
            &&slot(output,2).equals(slot(previous,2))&&slot(output,0).equals(slot(previous,0))&&slot(output,5).equals(slot(previous,5))
            &&ItemStack.of(slot(output,6)).getItem()==Items.DIAMOND&&denied(()->slot(output,3)));
        ck("N08","wrong native serial and owner cannot qualify even after an alternate base hash is rebound",
            refusesBase(b,now,old,n->slot(n,3).getCompound("tag").getCompound(LegacyPaidWitness.KEY).putString("serial",ISSUED.toString()))
            &&refusesBase(b,now,old,n->slot(n,3).getCompound("tag").getCompound(LegacyPaidWitness.KEY).putString("owner",PAID.toString())));
        ck("N09","exact epoch, realm, native subtype and key slot are mandatory",
            refusesBase(b,now,old,n->slot(n,3).getCompound("tag").getCompound(LegacyPaidWitness.KEY).putString("epoch","isolated-slot-epoch-01"))
            &&refusesBase(b,now,old,n->slot(n,3).getCompound("tag").getCompound(LegacyPaidWitness.KEY).putString("world","foreign_world"))
            &&refusesBase(b,now,old,n->slot(n,3).putString("id","minecraft:trial_key"))
            &&refusesBase(b,now,old,n->slot(n,3).getCompound("tag").getCompound(LegacyPaidWitness.KEY).putInt("slot",4)));
        ck("N10","legacy Bukkit category-only, modern Fabric shape and mixed metadata fail without import or fallback",
            refusesBase(b,now,old,n->{var t=new CompoundTag();var v=new CompoundTag();v.putString("excellentcrates:crate_key.id","example");t.put("PublicBukkitValues",v);slot(n,3).put("tag",t);})
            &&refusesBase(b,now,old,n->{var t=new CompoundTag();t.put("igs_crates_fixture_issued_identity",LegacyPaidWitness.key(OWNER,KEY));slot(n,3).put("tag",t);})
            &&refusesBase(b,now,old,n->slot(n,3).getCompound("tag").put("PublicBukkitValues",new CompoundTag())));
        ck("N11","copied serial in a second slot and a stacked native key are individually rejected",
            refusesBase(b,now,old,n->n.getList("Inventory",10).add(entry(7,key(OWNER,KEY))))
            &&refusesBase(b,now,old,n->slot(n,3).putByte("Count",(byte)2)));
        ck("N12","issued output cannot retain, move or replace original one-use key; duplicated award refuses",
            refusesPost(b,now,old,n->n.getList("Inventory",10).add(entry(3,key(OWNER,KEY))))
            &&refusesPost(b,now,old,n->n.getList("Inventory",10).add(entry(7,key(OWNER,KEY))))
            &&refusesPost(b,now,old,n->{var x=slot(n,6).copy();x.putByte("Slot",(byte)7);n.getList("Inventory",10).add(x);}));
        ck("N13","wrong persisted predecessor, missing original stack and different category/format do not permit key custody",
            denied(()->LegacyPaidWitness.inspect(now,bytes(base()),b))
            &&refusesBase(b,now,old,n->n.getList("Inventory",10).remove(1))
            &&refusesBase(b,now,old,n->slot(n,3).getCompound("tag").getCompound(LegacyPaidWitness.KEY).putString("crate","fixture-issued-gold"))
            &&refusesBase(b,now,old,n->slot(n,3).getCompound("tag").getCompound(LegacyPaidWitness.KEY).putString("format","igs.fixture.issued.v1")));
        var file=issued.resolve(OWNER+".dat");
        Files.delete(file);Files.createSymbolicLink(file,issued.resolve(OWNER+".dat_old"));
        ck("N14","no-follow read rejects a symlinked canonical path",denied(()->observation(issued,q)));
        Files.delete(file);Files.createLink(file,issued.resolve(OWNER+".dat_old"));
        ck("N15","same inode does not qualify as independent canonical and immediate backup",denied(()->observation(issued,q)));
        Files.delete(file);emit(file,now);
        ck("N16","exact native canonical and backup restored and verified read-only across repeated inspection",observation(issued,q).equals(observation(issued,q))
            &&Arrays.equals(now,Files.readAllBytes(file))&&Arrays.equals(old,Files.readAllBytes(issued.resolve(OWNER+".dat_old"))));
    }
    private static void before()throws Exception {
        seed();
        var e=engine();var original=bytes(base());var d=draft(Mode.ITEM_COST,PAID,null,null,original);
        var q=e.plan(d,catalog,DRAW).orElseThrow();
        ck("D01","exact common separate two-stage weighted quote pinned once from role-scoped MariaDB with no virtual balance funds",
           q.generation()==1&&q.pin().name().equals("gold")&&q.pin().chosen()==(DAY+1)*1000L&&draws==2&&counts().equals("1:0:0:0:0:0:0:0"));
        ck("D02","same attempt recovers an immutable reviewed plan; protected authorization required before reservation",
           e.plan(d,catalog,NEVER).filter(q::equals).isPresent()&&e.reserve(q)==HOLD);admit(q);
        ck("D03","exact item-cost reservation persists once; later same-mode and changed authorization cannot duplicate",
           e.reserve(q)==RESERVED_ONLY&&e.reserve(q)==ALREADY_RESERVED_ONLY&&counts().equals("1:1:0:0:0:0:0:0"));
        var now=bytes(result(load(original),q));emit(paid,now,original);nativePaid(q,now,original);
        var o=proof(paid,q);
        ck("D04","actual oriented stock files alone and reversed observation cannot acknowledge item debit",
           seen(paid,q).equals(HELD)&&e.record(o)==HOLD&&deniedDb(()->protect(new Observation(q,o.backup(),o.primary())),1452));
        protect(o);
        ck("D05","scoped read-only TLS independently detects exact paid observation, with two terminals still absent",
           seen(paid,q).equals(HOLDING)&&counts().equals("1:1:1:0:0:0:0:0"));
        ck("D06","same native hashes and no key still cannot plan issued successor until exact paired predecessor",
           e.plan(draft(Mode.ISSUED_KEY,ISSUED,PAID,KEY,now),catalog,NEVER).isEmpty());
        halt("ITEM_CUSTODY_OBSERVED_WITHOUT_RECEIPT",81);
    }
    private static void outage(String name)throws Exception{
        Path p=name.equals("paid-outage")?paid:issued;
        var prim=p.resolve(OWNER+".dat");var backup=p.resolve(OWNER+".dat_old");
        byte[] a=Files.readAllBytes(prim),b=Files.readAllBytes(backup);
        boolean refused=false;
        try(var check=connect(RD)){refused=check.isClosed();}catch(SQLException stopped){refused=stopped.getSQLState()!=null&&stopped.getSQLState().startsWith("08");}
        ck(name.equals("paid-outage")?"O01":"O02","actual MariaDB stopped, detached files intact, no fabricated local fallback or receipt",
           refused&&load(a).getInt("DataVersion")==3120&&load(b).getUUID("UUID").equals(OWNER)&&!sha(a).equals(sha(b))
               &&Arrays.equals(a,Files.readAllBytes(prim))&&Arrays.equals(b,Files.readAllBytes(backup)));
    }
    private static void paired(Quote q,Path path,String code,long completion)throws Exception {
        var e=engine();var o=proof(path,q);
        ck(code+"1","fresh Java17 and restarted TLS MariaDB finds the exact protected preterminal files without claiming completion",
           seen(path,q).equals(HOLDING)&&e.reserve(q)==ALREADY_RESERVED_ONLY);
        clock[0]=completion;
        var old=counts();
        var tr=AUTH+"forgewitness_fail_pair";
        sql("CREATE TRIGGER "+tr+" BEFORE INSERT ON "+MIRROR+
            " FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='private isolated second receipt rejection'");
        boolean denied=false;
        try{e.record(o);}catch(SQLException x){denied=x.getErrorCode()==1644;}
        finally{sql("DROP TRIGGER "+tr);}
        ck(code+"2","independent rejection on second terminal rolls back the first; exact native generation retained",
            denied&&old.equals(counts())&&seen(path,q).equals(HOLDING)&&o.equals(proof(path,q)));
        ck(code+"3","actual transactional paired record succeeds once; exact replay is history-only and altered pair remains held",
           e.record(o)==RECORDED_ONLY&&e.record(o)==HISTORICAL_ONLY&&e.reserve(q)==HISTORICAL_ONLY
           &&e.record(new Observation(q,o.backup(),o.primary()))==HOLD&&seen(path,q).equals(PAIRED)&&o.equals(proof(path,q)));
    }
    private static void paidResume()throws Exception{
        var q=stored(PAID);clock[0]=DAY+5;
        var e=engine();var first=proof(paid,q);byte[] old=Files.readAllBytes(paid.resolve(OWNER+".dat"));
        ck("P04","wrong protecting CA and numeric hostname unable to observe exact detached stock on verified TLS",
           seen(paid,q,db(RD,"localhost","F119_WRONG_CA")).equals(HELD)&&seen(paid,q,db(RD,"127.0.0.1","F119_CA")).equals(HELD));
        sql("INSERT INTO "+GAME+" SELECT attempt,binding,primary_bytes,backup_bytes,"+((DAY+5)*1000L)+",0 FROM "+OBS);
        ck("P05","independently present one-sided paid terminal is explicitly held, not accepted or repaired by witness",
            seen(paid,q).equals(HELD)&&e.record(first)==HOLD);
        sql("DELETE FROM "+GAME);
        paired(q,paid,"P0",DAY+5);
        clock[0]=DAY+10;
        var d=draft(Mode.ISSUED_KEY,ISSUED,PAID,KEY,old);
        ck("D07","unregistered legacy key and unauthorized issuer role cannot obtain a weighted quote",
            e.plan(d,catalog,NEVER).isEmpty()&&deniedDb(()->issue(REC,OWNER,EPOCH,3),1142));
        issue(ISS,PAID,EPOCH,3);
        ck("D08","a registered serial scoped to the wrong owner stays ineligible",e.plan(d,catalog,NEVER).isEmpty());
        sql("DELETE FROM "+AUTH+"mixed_issuer");
        issue(ISS,OWNER,"foreign-or-expired-epoch",3);
        ck("D09","serial from another world epoch is not reinterpreted as a current collectible",e.plan(d,catalog,NEVER).isEmpty());
        sql("DELETE FROM "+AUTH+"mixed_issuer");
        issue(ISS,OWNER,EPOCH,3);
        var v=e.plan(d,catalog,DRAW).orElseThrow();
        ck("D10","reviewed scoped physical opening uses real paired predecessor, excludes same-owner DAILY gold and draws exact diamond",
            v.prior().equals(q.attempt())&&v.base().equals(first.primary())&&v.pin().name().equals("gem")&&draws==2);
        admit(v);
        ck("D11","issued native primary cannot be acknowledged until one protected reservation for exact serial and slot",
            e.reserve(v)==RESERVED_ONLY&&e.reserve(v)==ALREADY_RESERVED_ONLY);
        byte[] now=bytes(result(load(old),v));emit(issued,now,old);nativeIssued(v,now,old);
        var witness=proof(issued,v);
        ck("D12","native issued output alone still holds before independent SQL witness; wrong lease cannot substitute for quote",
           e.record(witness)==HOLD&&seen(issued,v).equals(HELD)
           &&e.record(new Observation(new Quote(v.owner(),v.attempt(),PAID,v.mode(),v.generation(),v.prior(),v.serial(),
                v.award(),v.count(),v.base(),v.other(),v.pin()),witness.primary(),witness.backup()))==HOLD);
        protect(witness);
        var foreign=variant(now,x->x.putLong("unrelated-save-shape",4L));emit(issued.resolve(OWNER+".dat"),foreign);
        ck("D13","byte-spliced canonical image fails both stock shape and protected receipt observation",
           seen(issued,v).equals(HELD)&&denied(()->observation(issued,v)));
        emit(issued.resolve(OWNER+".dat"),now);
        ck("D14","issued key debit and reward under one canonical snapshot, final two SQL rows still absent",
           seen(issued,v).equals(HOLDING)&&counts().equals("2:2:2:1:1:0:0:0"));
        halt("ISSUED_CUSTODY_OBSERVED_WITHOUT_RECEIPT",82);
    }
    private static void issuedResume()throws Exception {
        var q=stored(ISSUED);clock[0]=DAY+15;
        ck("I04","ro SQL account lacks even no-op permission to change physical-key or terminal",deniedDb(()->{
            try(var c=connect(RD);var s=c.createStatement()){s.executeUpdate("UPDATE "+AUTH+"mixed_issuer SET origin=origin WHERE 1=0");}
        },1142));
        sql("UPDATE "+AUTH+"gate_epoch SET active=0");
        ck("I05","disabled authority holds valid issued bytes, no terminal write",seen(issued,q).equals(HELD)&&engine().record(proof(issued,q))==HOLD);
        sql("UPDATE "+AUTH+"gate_epoch SET active=1");
        paired(q,issued,"I0",DAY+15);
        var p=proof(issued,q);
        var clone=new Quote(q.owner(),new UUID(0x466f726765L,3),PAID,Mode.ISSUED_KEY,3,q.attempt(),KEY,8,1,p.primary(),q.other(),null);
        ck("I06","copied serial is denied for another opening after terminal; neither SQL balance nor vote changes",
         engine().plan(clone,catalog,NEVER).isEmpty()&&counts().equals("2:2:2:2:2:0:0:0")&&seen(issued,q).equals(PAIRED));
    }
    private static void verify()throws Exception{
        clock[0]=DAY+30;var p=stored(PAID);var i=stored(ISSUED);
        var proofOne=proof(paid,p);var proofTwo=proof(issued,i);
        ck("V01","final DB restart preserves same exact paid and issued read-only native histories; latest use will not grant again",
            seen(paid,p).equals(PAIRED)&&seen(issued,i).equals(PAIRED)&&engine().record(proofOne)==HISTORICAL_ONLY
            &&engine().record(proofTwo)==HISTORICAL_ONLY);
        ck("V02","actual final stock-format reload proves exact ordered predecessor hashes and unchanged fixture inventory outside two transitions",
            proofOne.primary().equals(proofTwo.backup())&&counts().equals("2:2:2:2:2:0:0:0")&&p.pin().name().equals("gold")
            &&i.pin().name().equals("gem")&&draws==0&&i.prior().equals(p.attempt()));
    }
    private static void halt(String phase,int code){
        System.out.println("QA DETACHED FORGE119 HALT "+phase);System.out.flush();Runtime.getRuntime().halt(code);
    }
    public static void main(String[] a)throws Exception{
        if(!Boolean.getBoolean("igs.crates.native-timer.private-qa"))throw new IllegalStateException("Exact local fixture only");
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        root=Path.of(a[1]);paid=root.resolve("paid/playerdata");issued=root.resolve("issued/playerdata");
        catalog=WeightedPolicy.read(Path.of("fixtures/review-a.weights"));
        switch(a[0]){
            case "before"->before();
            case "paid-outage","issued-outage"->outage(a[0]);
            case "paid-resume"->paidResume();
            case "issued-resume"->issuedResume();
            case "verify"->verify();
            default->throw new IllegalArgumentException("Unrecognized private proof phase");
        }
    }
}
