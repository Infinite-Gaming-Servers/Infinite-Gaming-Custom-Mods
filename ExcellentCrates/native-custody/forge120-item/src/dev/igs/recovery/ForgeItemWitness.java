package dev.igs.recovery;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.zip.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static dev.igs.recovery.ItemCostProof.*;

/** Detached file reader for the one synthetic legacy Forge ITEM_COST shape; no stock writer or authority. */
final class ForgeItemWitness {
    static final UUID OWNER=UUID.fromString("f06e1200-0101-4047-9120-c00a17202301");
    static final int DATA=3465, COMPRESSED=1<<20, INFLATED=1<<22;
    static final String OTHER="minecraft:stone", DATA_CARRIER="ForgeData";
    static final String LINE="igs_forge120_item_stock_custody_qa_v2", MARK="igs_forge120_item_cost_receipt_qa_v2";
    private static final String DOMAIN="forge-1.20.1-47.4.23-detached";
    private static final Set<String> PLAIN=Set.of("Slot","id","Count"), TAGGED=Set.of("Slot","id","Count","tag");
    private static final Set<String> IDS=Set.of(COST,REWARD,OTHER);
    private static final Set<String> FOREIGN=Set.of("NeoForgeData","igs_slot_item_cost_receipt","igs_crates_qa_lineage",
        "igs_crates_offline_escrow_generation","igs_crates_f120_stock_custody_qa_v1");
    private static final Set<String> SCOPE=Set.of("owner","attempt","binding","world","epoch","mode","version","generation","chargeSlot","rewardSlot");
    record Stack(String id,int count,String canonical,String marker){}
    record Image(String hash,String unchanged,int selected,Map<Integer,Stack> slots,String lineage){}
    record Pair(Image primary,Image backup){}
    private ForgeItemWitness(){}
    private static void need(boolean ok)throws IOException{if(!ok)throw new IOException("Outside the pinned Forge ITEM_COST witness");}
    private static long le32(byte[] z,int p){
        return (z[p]&255L)|((z[p+1]&255L)<<8)|((z[p+2]&255L)<<16)|((z[p+3]&255L)<<24);
    }
    static CompoundTag decode(byte[] z)throws IOException{
        need(z!=null&&z.length>=19&&z.length<=COMPRESSED&&(z[0]&255)==31&&(z[1]&255)==139&&z[2]==8&&z[3]==0);
        var deflated=new Inflater(true);var payload=new ByteArrayOutputStream();var crc=new CRC32();
        try{
            deflated.setInput(z,10,z.length-10);
            byte[] buf=new byte[8192];
            while(!deflated.finished()){
                int n=deflated.inflate(buf);
                need((n>0||deflated.finished())&&n<=INFLATED-payload.size());
                payload.write(buf,0,n);crc.update(buf,0,n);
            }
            need(deflated.getRemaining()==8&&crc.getValue()==le32(z,z.length-8)&&payload.size()==le32(z,z.length-4));
        }catch(DataFormatException bad){throw new IOException("Invalid single stock GZIP member",bad);}
        finally{deflated.end();}
        try(var in=new DataInputStream(new ByteArrayInputStream(payload.toByteArray()))){
            var tag=NbtIo.read(in,new NbtAccounter(INFLATED));
            need(tag!=null&&in.read()==-1);return tag;
        }
    }
    private static String typed(CompoundTag mark)throws IOException{
        need(mark.getAllKeys().equals(SCOPE)&&mark.contains("generation",Tag.TAG_LONG)
                &&mark.contains("chargeSlot",Tag.TAG_INT)&&mark.contains("rewardSlot",Tag.TAG_INT));
        for(String key:List.of("owner","attempt","binding","world","epoch","mode","version"))need(mark.contains(key,Tag.TAG_STRING));
        need(mark.getLong("generation")==1&&mark.getInt("chargeSlot")==COST_SLOT&&mark.getInt("rewardSlot")==PRIZE_SLOT
             &&OWNER.toString().equals(mark.getString("owner"))&&REALM.equals(mark.getString("world"))&&EPOCH.equals(mark.getString("epoch"))
             &&MODE.equals(mark.getString("mode"))&&DOMAIN.equals(mark.getString("version"))
             &&mark.getString("binding").matches("[a-f0-9]{64}"));
        String s=mark.getString("attempt");
        try{need(UUID.fromString(s).toString().equals(s));}catch(IllegalArgumentException bad){throw new IOException("Noncanonical attempt",bad);}
        return mark.toString();
    }
    static CompoundTag marker(Quote q){
        var m=new CompoundTag();
        m.putString("owner",q.owner().toString());m.putString("attempt",q.attempt().toString());m.putString("binding",q.binding());
        m.putString("world",REALM);m.putString("epoch",EPOCH);m.putString("mode",MODE);m.putString("version",DOMAIN);
        m.putLong("generation",1L);m.putInt("chargeSlot",COST_SLOT);m.putInt("rewardSlot",PRIZE_SLOT);
        return m;
    }
    private static String fingerprint(Map<Integer,Stack> slots,CompoundTag stable)throws IOException{
        var bytes=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(bytes)){
            for(var e:slots.entrySet()){
                if(e.getKey()==COST_SLOT||e.getKey()==PRIZE_SLOT)continue;
                out.writeInt(e.getKey());field(out,e.getValue().canonical());
            }
            out.writeInt(-1);field(out,stable.toString());
        }
        return sha(bytes.toByteArray());
    }
    private static void field(DataOutputStream out,String data)throws IOException{
        byte[] bytes=data.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        out.writeInt(bytes.length);out.write(bytes);
    }
    @SuppressWarnings("deprecation")
    static Image parse(byte[] bytes)throws IOException{
        var doc=decode(bytes);
        if(!(doc.get("Inventory") instanceof ListTag rows))throw new IOException("Expected stock Inventory list");
        need(SharedConstants.getCurrentVersion().getDataVersion().getVersion()==DATA
             &&doc.contains("DataVersion",Tag.TAG_INT)&&doc.getInt("DataVersion")==DATA&&doc.hasUUID("UUID")&&OWNER.equals(doc.getUUID("UUID"))
             &&doc.contains("SelectedItemSlot",Tag.TAG_INT)&&doc.getInt("SelectedItemSlot")>=0&&doc.getInt("SelectedItemSlot")<=8
             &&(rows.isEmpty()||rows.getElementType()==Tag.TAG_COMPOUND)&&rows.size()<=41);
        need(FOREIGN.stream().noneMatch(doc::contains)&&(!doc.contains(DATA_CARRIER)||doc.contains(DATA_CARRIER,Tag.TAG_COMPOUND))
             &&(!doc.contains("ForgeCaps")||doc.contains("ForgeCaps",Tag.TAG_COMPOUND)));
        var forge=doc.getCompound(DATA_CARRIER);
        need(FOREIGN.stream().noneMatch(forge::contains));
        String lineage=null;
        if(forge.contains(LINE)){
            need(forge.contains(LINE,Tag.TAG_COMPOUND));
            lineage=typed(forge.getCompound(LINE));
        }
        var items=new TreeMap<Integer,Stack>();
        for(int k=0;k<rows.size();k++){
            var raw=rows.getCompound(k);
            boolean tagged=raw.contains("tag");
            need(raw.getAllKeys().equals(tagged?TAGGED:PLAIN)&&raw.contains("Slot",Tag.TAG_BYTE)&&raw.contains("Count",Tag.TAG_BYTE)
                 &&raw.contains("id",Tag.TAG_STRING)&&(!tagged||raw.contains("tag",Tag.TAG_COMPOUND)));
            int slot=Byte.toUnsignedInt(raw.getByte("Slot")), amount=raw.getByte("Count");
            String key=raw.getString("id");
            // Refuse all unknown item classes before invoking the stock decoder.
            need((slot<36||slot>=100&&slot<=103||slot==150)&&!items.containsKey(slot)&&IDS.contains(key)&&amount>=1&&amount<=64);
            String mark=null;
            if(tagged){
                var extras=raw.getCompound("tag");
                need(REWARD.equals(key)&&amount==GIVE&&slot==PRIZE_SLOT&&extras.getAllKeys().equals(Set.of(MARK))
                     &&extras.contains(MARK,Tag.TAG_COMPOUND));
                mark=typed(extras.getCompound(MARK));
            }
            var item=ItemStack.of(raw.copy());
            need(!item.isEmpty()&&item.getCount()==amount&&item.getCount()<=item.getMaxStackSize()
                 &&key.equals(BuiltInRegistries.ITEM.getKey(item.getItem()).toString()));
            var encoded=item.save(new CompoundTag());
            encoded.putByte("Slot",(byte)slot);
            need(encoded.equals(raw));
            items.put(slot,new Stack(key,amount,raw.toString(),mark));
        }
        var preserved=doc.copy();
        preserved.remove("Inventory");
        if(preserved.contains(DATA_CARRIER)){
            var extra=preserved.getCompound(DATA_CARRIER);
            extra.remove(LINE);
            if(extra.isEmpty())preserved.remove(DATA_CARRIER);
        }
        return new Image(sha(bytes),fingerprint(items,preserved),doc.getInt("SelectedItemSlot"),Map.copyOf(items),lineage);
    }
    private static boolean plain(Stack s,String id,int n){
        return n==0?s==null:s!=null&&n==s.count()&&id.equals(s.id())&&s.marker()==null;
    }
    static boolean before(Image pre,Quote q){
        return q!=null&&OWNER.equals(q.owner())&&q.startingCount()==5&&pre!=null&&q.base().equals(pre.hash())
               &&q.others().equals(pre.unchanged())&&pre.lineage()==null&&pre.slots().get(PRIZE_SLOT)==null
               &&plain(pre.slots().get(COST_SLOT),COST,q.startingCount())&&plain(pre.slots().get(5),OTHER,1)
               &&pre.slots().size()==2;
    }
    static boolean binds(Pair pair,Quote q){
        if(pair==null||!before(pair.backup(),q)||pair.primary()==null)return false;
        var after=pair.primary();var gold=after.slots().get(PRIZE_SLOT);var mark=marker(q).toString();
        return !q.base().equals(after.hash())&&after.unchanged().equals(q.others())&&after.selected()==pair.backup().selected()
            &&after.slots().size()==3&&mark.equals(after.lineage())&&gold!=null&&REWARD.equals(gold.id())&&gold.count()==GIVE
            &&mark.equals(gold.marker())&&plain(after.slots().get(COST_SLOT),COST,q.remainder())&&plain(after.slots().get(5),OTHER,1);
    }
    static Observed observed(Pair pair,Quote q)throws IOException{
        need(binds(pair,q));return new Observed(q,pair.primary().hash(),pair.backup().hash());
    }
    private static BasicFileAttributes at(Path file)throws IOException{
        return Files.readAttributes(file,BasicFileAttributes.class,NOFOLLOW_LINKS);
    }
    private static boolean safe(Path f,BasicFileAttributes a)throws IOException{
        return a.isRegularFile()&&!a.isSymbolicLink()&&a.fileKey()!=null&&a.size()>0&&a.size()<=COMPRESSED
             &&((Number)Files.getAttribute(f,"unix:nlink",NOFOLLOW_LINKS)).longValue()==1&&f.equals(f.toRealPath());
    }
    private static boolean same(BasicFileAttributes a,BasicFileAttributes b){
        return Objects.equals(a.fileKey(),b.fileKey())&&a.size()==b.size()&&a.lastModifiedTime().equals(b.lastModifiedTime())
             &&a.creationTime().equals(b.creationTime());
    }
    private static byte[] read(Path f)throws IOException{
        try(var stream=Files.newInputStream(f,StandardOpenOption.READ,NOFOLLOW_LINKS)){return stream.readNBytes(COMPRESSED+1);}
    }
    static Optional<Pair> pair(Path path){
        if(path==null||!path.isAbsolute()||!path.normalize().equals(path))return Optional.empty();
        Path primary=path.resolve(OWNER+".dat"),prior=path.resolve(OWNER+".dat_old");
        try{
            var parent=at(path);var a=at(primary);var b=at(prior);
            need(path.equals(path.toRealPath())&&parent.fileKey()!=null&&parent.isDirectory()&&safe(primary,a)&&safe(prior,b)
                &&!a.fileKey().equals(b.fileKey()));
            byte[] first=read(primary),second=read(prior);
            need(first.length==a.size()&&second.length==b.size()&&Arrays.equals(first,read(primary))&&Arrays.equals(second,read(prior)));
            var endA=at(primary);var endB=at(prior);
            need(safe(primary,endA)&&safe(prior,endB)&&same(a,endA)&&same(b,endB)&&parent.fileKey().equals(at(path).fileKey())
                 &&path.equals(path.toRealPath()));
            return Optional.of(new Pair(parse(first),parse(second)));
        }catch(IOException|RuntimeException rejected){return Optional.empty();}
    }
}
