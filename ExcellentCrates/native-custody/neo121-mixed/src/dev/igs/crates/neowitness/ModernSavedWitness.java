package dev.igs.crates.neowitness;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.zip.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.READ;

/** Strict read-only verifier for a controlled native NeoForge 1.21.1 detached save pair, never a save or gameplay API. */
final class ModernSavedWitness {
    static final int TARGET_DATA=3955, MAX_GZIP=1<<20, MAX_NBT=1<<22;
    static final String MARK="igs_slot_native_receipt";
    record Image(String hash,Map<Integer,CompoundTag> inventory,CompoundTag shell){}
    static final String CUSTOM="minecraft:custom_data";
    record Pair(String canonical,String backup){}
    private ModernSavedWitness(){}
    private static void require(boolean ok)throws IOException{if(!ok)throw new IOException("Unverified exact NeoForge 1.21.1 save witness");}
    static CompoundTag mark(FreeQuote q){
        var d=new CompoundTag();
        d.putString("attempt",q.attempt().toString());d.putString("owner",q.owner().toString());d.putString("world",FreeQuote.REALM);
        d.putString("epoch",FreeQuote.EPOCH);d.putString("binding",q.binding());d.putLong("generation",1);
        d.putInt("slot",q.slot());return d;
    }
    private static long le32(byte[] z,int p){
        return (z[p]&255L)|((z[p+1]&255L)<<8)|((z[p+2]&255L)<<16)|((z[p+3]&255L)<<24);
    }
    static CompoundTag decode(byte[] zip)throws IOException {
        require(zip.length>=19&&zip.length<=MAX_GZIP&&(zip[0]&255)==31&&(zip[1]&255)==139&&zip[2]==8&&zip[3]==0);
        var deflate=new Inflater(true);var exact=new ByteArrayOutputStream();var crc=new CRC32();
        try{
            deflate.setInput(zip,10,zip.length-10);
            var b=new byte[8192];
            while(!deflate.finished()){
                int n=deflate.inflate(b);require(n>0||deflate.finished());
                require(n<=MAX_NBT-exact.size());exact.write(b,0,n);crc.update(b,0,n);
            }
            require(deflate.getRemaining()==8&&crc.getValue()==le32(zip,zip.length-8)&&exact.size()==le32(zip,zip.length-4));
        }catch(DataFormatException x){throw new IOException("Invalid gzip save member",x);}
        finally{deflate.end();}
        byte[] unz=exact.toByteArray();
        // Native NBT overwrites duplicate names. Check grammar/bounds before accepting the official parse.
        try(var input=new DataInputStream(new ByteArrayInputStream(unz))){
            require(input.readUnsignedByte()==Tag.TAG_COMPOUND&&input.readUTF().isEmpty());
            scan(input,Tag.TAG_COMPOUND,0,new int[]{24000});require(input.read()==-1);
        }
        try(var input=new DataInputStream(new ByteArrayInputStream(unz))){
            var doc=NbtIo.read(input,NbtAccounter.create(MAX_NBT));
            require(doc!=null&&input.read()==-1);return doc;
        }catch(RuntimeException x){throw new IOException("Invalid native NBT",x);}
    }
    private static void scan(DataInputStream in,int kind,int depth,int[] remaining)throws IOException{
        require(depth<=32&&--remaining[0]>=0);
        switch(kind){
            case Tag.TAG_BYTE->in.skipNBytes(1);
            case Tag.TAG_SHORT->in.skipNBytes(2);
            case Tag.TAG_INT,Tag.TAG_FLOAT->in.skipNBytes(4);
            case Tag.TAG_LONG,Tag.TAG_DOUBLE->in.skipNBytes(8);
            case Tag.TAG_STRING->require(in.readUTF().length()<=8192);
            case Tag.TAG_BYTE_ARRAY,Tag.TAG_INT_ARRAY,Tag.TAG_LONG_ARRAY->{
                int n=in.readInt();require(n>=0&&n<=131072);
                in.skipNBytes((long)n*(kind==Tag.TAG_BYTE_ARRAY?1:kind==Tag.TAG_INT_ARRAY?4:8));
            }
            case Tag.TAG_LIST->{
                int t=in.readUnsignedByte(),n=in.readInt();
                require(t<=Tag.TAG_LONG_ARRAY&&n>=0&&n<=2048&&(t!=Tag.TAG_END||n==0));
                for(int i=0;i<n;i++)scan(in,t,depth+1,remaining);
            }
            case Tag.TAG_COMPOUND->{
                var names=new HashSet<String>();
                for(int t;(t=in.readUnsignedByte())!=Tag.TAG_END;){
                    String key=in.readUTF();require(!key.isEmpty()&&key.length()<=128&&names.add(key));
                    scan(in,t,depth+1,remaining);
                }
            }
            default->require(false);
        }
    }
    // A fully decoded, deliberately bounded detached vanilla player envelope, not an arbitrary world/player-data format.
    // Unsupported saved data (effects, capabilities, vehicles, external state, etc.) fails closed rather than being ignored.
    private static final Set<String> WHOLE=Set.of("DataVersion","UUID","Inventory","Pos","Rotation","Motion",
        "Dimension","Health","Air","Fire","OnGround","SelectedItemSlot");
    private static boolean vector(CompoundTag n,String key,int kind,int len,double max)throws IOException {
        require(n.get(key) instanceof ListTag);
        var list=(ListTag)n.get(key);
        if(list.getElementType()!=kind||list.size()!=len)return false;
        for(int i=0;i<len;i++){
            double v=kind==Tag.TAG_DOUBLE?list.getDouble(i):list.getFloat(i);
            if(!Double.isFinite(v)||Math.abs(v)>max)return false;
        }
        return true;
    }
    private static CompoundTag shell(CompoundTag n,UUID owner)throws IOException {
        require(n.getAllKeys().equals(WHOLE)&&n.contains("DataVersion",Tag.TAG_INT)&&n.getInt("DataVersion")==TARGET_DATA
            &&n.hasUUID("UUID")&&n.getUUID("UUID").equals(owner)
            &&vector(n,"Pos",Tag.TAG_DOUBLE,3,30000000)&&vector(n,"Motion",Tag.TAG_DOUBLE,3,32)
            &&vector(n,"Rotation",Tag.TAG_FLOAT,2,360)
            &&n.contains("Dimension",Tag.TAG_STRING)&&"minecraft:overworld".equals(n.getString("Dimension"))
            &&n.contains("Health",Tag.TAG_FLOAT)&&Float.isFinite(n.getFloat("Health"))&&n.getFloat("Health")>0&&n.getFloat("Health")<=20
            &&n.contains("Air",Tag.TAG_SHORT)&&n.getShort("Air")>=-20&&n.getShort("Air")<=300
            &&n.contains("Fire",Tag.TAG_SHORT)&&n.getShort("Fire")>=-20
            &&n.contains("OnGround",Tag.TAG_BYTE)&&(n.getByte("OnGround")==0||n.getByte("OnGround")==1)
            &&n.contains("SelectedItemSlot",Tag.TAG_INT)&&n.getInt("SelectedItemSlot")>=0&&n.getInt("SelectedItemSlot")<9);
        var content=n.copy();content.remove("Inventory");return content;
    }
    static ItemStack item(CompoundTag raw,RegistryAccess registries)throws IOException {
        var encoded=raw.copy();encoded.remove("Slot");
        // Stock codec consumes the *live-shaped* registry context; require exact save round trip, no partial coercion or stripped fields.
        require(registries!=null&&registries.registryOrThrow(Registries.ITEM)==BuiltInRegistries.ITEM);
        var i=ItemStack.parse(registries,encoded).orElseThrow(()->new IOException("Incomplete native component item"));
        require(!i.isEmpty()&&i.getCount()>0&&i.getCount()<=i.getMaxStackSize()
            &&BuiltInRegistries.ITEM.getKey(i.getItem()).toString().equals(encoded.getString("id"))
            &&(encoded.contains("count")?encoded.contains("count",Tag.TAG_INT)&&encoded.getInt("count")==i.getCount():i.getCount()==1)
            &&encoded.equals(i.save(registries)));
        if(encoded.contains("components")){
            var c=encoded.getCompound("components");
            require(encoded.contains("components",Tag.TAG_COMPOUND)&&c.getAllKeys().equals(Set.of(CUSTOM))
                &&c.contains(CUSTOM,Tag.TAG_COMPOUND));
            var declared=i.get(DataComponents.CUSTOM_DATA);
            require(declared!=null&&declared.copyTag().equals(c.getCompound(CUSTOM)));
        } else require(i.get(DataComponents.CUSTOM_DATA)==null);
        return i;
    }
    static Image image(byte[] raw,UUID owner,RegistryAccess registries)throws IOException{
        var d=decode(raw);var whole=shell(d,owner);
        require(d.get("Inventory") instanceof ListTag);
        var entries=d.getList("Inventory",Tag.TAG_COMPOUND);
        require(entries.equals(d.get("Inventory"))&&entries.size()<=41);
        var slots=new TreeMap<Integer,CompoundTag>();
        int last=-1;
        for(int k=0;k<entries.size();k++){
            var tag=entries.getCompound(k);
            require(tag.contains("Slot",Tag.TAG_BYTE)&&tag.contains("id",Tag.TAG_STRING));
            var keys=new HashSet<>(Set.of("Slot","id"));
            if(tag.contains("count"))keys.add("count");
            if(tag.contains("components"))keys.add("components");
            require(tag.getAllKeys().equals(keys));
            int slot=Byte.toUnsignedInt(tag.getByte("Slot"));
            require(slot>last&&(slot<36||(slot>=100&&slot<=103)||slot==150)&&slots.put(slot,tag)==null);
            last=slot;
            item(tag,registries);
        }
        return new Image(FreeQuote.sha(raw),Map.copyOf(slots),whole);
    }
    private static BasicFileAttributes attrs(Path p)throws IOException{return Files.readAttributes(p,BasicFileAttributes.class,NOFOLLOW_LINKS);}
    private static boolean equivalent(BasicFileAttributes a,BasicFileAttributes b){
        return a.fileKey()!=null&&a.fileKey().equals(b.fileKey())&&a.size()==b.size()&&a.lastModifiedTime().equals(b.lastModifiedTime())&&
            b.isRegularFile()&&!b.isSymbolicLink();
    }
    private static byte[] file(Path p,BasicFileAttributes a)throws IOException{
        require(a.isRegularFile()&&a.fileKey()!=null&&a.size()>0&&a.size()<=MAX_GZIP&&p.toRealPath().equals(p)
            &&Integer.valueOf(1).equals(Files.getAttribute(p,"unix:nlink",NOFOLLOW_LINKS)));
        try(var f=FileChannel.open(p,READ,NOFOLLOW_LINKS)){
            require(equivalent(a,attrs(p)));
            var out=new ByteArrayOutputStream();var buf=ByteBuffer.allocate(8192);
            for(int n;(n=f.read(buf))!=-1;){
                require(n>0&&n<=MAX_GZIP-out.size());out.write(buf.array(),0,n);buf.clear();
            }
            require(out.size()==a.size()&&equivalent(a,attrs(p)));return out.toByteArray();
        }
    }
    private static byte[][] snapshots(Path directory,UUID owner)throws IOException{
        require(directory!=null&&owner!=null);
        Path d=directory.toAbsolutePath().normalize();
        require(d.getFileName().toString().equals("playerdata")&&d.toRealPath().equals(d));
        var parent=attrs(d);require(parent.isDirectory()&&parent.fileKey()!=null);
        Path p=d.resolve(owner+".dat"), b=d.resolve(owner+".dat_old");
        var p0=attrs(p);var b0=attrs(b);require(p0.fileKey()!=null&&b0.fileKey()!=null&&!p0.fileKey().equals(b0.fileKey()));
        byte[] a=file(p,p0),old=file(b,b0);
        require(Arrays.equals(a,file(p,p0))&&Arrays.equals(old,file(b,b0))&&parent.fileKey().equals(attrs(d).fileKey()));
        return new byte[][]{a,old};
    }
    static Pair read(Path directory,FreeQuote q,RegistryAccess registries)throws IOException{
        require(q!=null);var files=snapshots(directory,q.owner());
        return inspect(files[0],files[1],q,registries);
    }
    static Pair readMixed(Path directory,MixedQuote q,RegistryAccess registries)throws IOException{
        require(q!=null);var files=snapshots(directory,q.owner());
        return ModernMixedWitness.inspect(files[0],files[1],q,registries);
    }
    static Pair inspect(byte[] canonical,byte[] backup,FreeQuote q,RegistryAccess registries)throws IOException{
        require(q!=null&&canonical!=null&&backup!=null&&registries!=null);
        try{
            var p=image(canonical,q.owner(),registries);var b=image(backup,q.owner(),registries);
            require(q.base().equals(b.hash())&&!q.base().equals(p.hash())&&p.shell().equals(b.shell()));
            var post=new TreeMap<>(p.inventory());var before=b.inventory();
            require(!before.containsKey(q.slot())&&before.containsKey(0));
            var held=item(before.get(0),registries);
            require(held.getItem()==Items.IRON_INGOT&&held.getCount()==5&&held.get(DataComponents.CUSTOM_DATA)==null);
            for(var entry:before.values())require(!entry.contains("components"));
            var reward=post.remove(q.slot());
            require(reward!=null&&reward.getAllKeys().equals(Set.of("Slot","id","count","components"))
                &&reward.getString("id").equals(FreeQuote.ITEM)&&reward.getInt("count")==FreeQuote.COUNT);
            var nativeItem=item(reward,registries);
            CustomData data=nativeItem.get(DataComponents.CUSTOM_DATA);
            require(nativeItem.getItem()==Items.GOLD_INGOT&&data!=null);
            var tag=data.copyTag();
            require(tag.getAllKeys().equals(Set.of(MARK))&&tag.contains(MARK,Tag.TAG_COMPOUND)&&
                mark(q).equals(tag.getCompound(MARK))&&post.equals(before));
            return new Pair(p.hash(),b.hash());
        }catch(IllegalStateException|ArithmeticException malformed){
            throw new IOException("Unsupported native fixture state",malformed);
        }
    }
}
