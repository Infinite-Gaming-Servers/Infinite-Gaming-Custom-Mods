package dev.igs.recovery;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import static dev.igs.recovery.ItemCostProof.*;
import static dev.igs.recovery.ForgeItemWitness.*;

/** Only constructs and publishes detached stock-format bytes in private fixture paths. No player or writer shim. */
public final class DetachedFixture {
    static final UUID ATTEMPT=UUID.fromString("f06e1200-0202-4047-9120-c00a17202301");
    static final UUID LEASE=UUID.fromString("f06e1200-0303-4047-9120-c00a17202301");
    private DetachedFixture(){}
    static void init(){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();}
    static CompoundTag inventory(int slot,Item item,int amount,Quote q){
        var stack=new ItemStack(item,amount);
        if(q!=null){
            var witness=new CompoundTag();witness.put(MARK,marker(q));stack.setTag(witness);
        }
        var raw=stack.save(new CompoundTag());raw.putByte("Slot",(byte)slot);return raw;
    }
    static CompoundTag doc(Quote q){
        var n=new CompoundTag();var rows=new ListTag();
        n.putInt("DataVersion",DATA);n.putUUID("UUID",OWNER);n.putInt("SelectedItemSlot",0);
        var carrier=new CompoundTag();carrier.putString("PreservedDemo","original");
        var caps=new CompoundTag();caps.putInt("PreservedFixture",9);n.put("ForgeCaps",caps);
        rows.add(inventory(0,Items.IRON_INGOT,q==null?5:q.remainder(),null));
        if(q!=null){rows.add(inventory(2,Items.GOLD_INGOT,2,q));carrier.put(LINE,marker(q));}
        rows.add(inventory(5,Items.STONE,1,null));
        n.put(DATA_CARRIER,carrier);n.put("Inventory",rows);
        return n;
    }
    static byte[] bytes(CompoundTag root)throws IOException{
        var out=new ByteArrayOutputStream();
        try(var gzip=new DataOutputStream(new GZIPOutputStream(out))){NbtIo.write(root,gzip);}
        return out.toByteArray();
    }
    static byte[] beforeBytes()throws IOException{return bytes(doc(null));}
    static byte[] afterBytes(Quote q)throws IOException{return bytes(doc(q));}
    static Quote quote()throws IOException{
        var before=parse(beforeBytes());return new Quote(OWNER,ATTEMPT,LEASE,before.hash(),before.unchanged(),5);
    }
    static Path nativePath(Path root,String suffix){
        if(!Set.of(".dat",".dat_old").contains(suffix))throw new IllegalArgumentException();
        return root.resolve(OWNER+suffix);
    }
    static void setPair(Path root,byte[] primary,byte[] previous)throws IOException{
        var p=nativePath(root,".dat");var b=nativePath(root,".dat_old");
        Files.write(p,primary,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
        Files.write(b,previous,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
        for(var f:List.of(p,b))try(var c=FileChannel.open(f,StandardOpenOption.WRITE)){c.force(true);}
        try(var directory=FileChannel.open(root,StandardOpenOption.READ)){directory.force(true);}
    }
    private static boolean refused(CompoundTag tag)throws Exception{
        try{parse(bytes(tag));return false;}catch(IOException expected){return true;}
    }
    private static void pass(String key,boolean ok){
        if(!ok)throw new AssertionError(key);System.out.println("PASS N "+key);
    }
    static void mainProof(Path root)throws Exception{
        var q=quote();byte[] before=beforeBytes(),after=afterBytes(q);
        var baseline=parse(before);var post=parse(after);
        pass("detached actual official Mojang stock codec matches exact Forge 1.20.1 DataVersion 3465",
            SharedConstants.getCurrentVersion().getDataVersion().getVersion()==3465&&before(baseline,q));
        pass("one exact detached ITEM_COST observation is five-to-two iron, one two-gold stack and unchanged stone",
            binds(new Pair(post,baseline),q)&&post.slots().get(0).count()==2&&post.slots().get(2).count()==2);
        pass("current primary does not qualify as the immediate original predecessor",!binds(new Pair(post,post),q));
        pass("an unrelated quote or same-player different attempt cannot reuse a correct detached image",
            !binds(new Pair(post,baseline),new Quote(OWNER,new UUID(1,1),LEASE,q.base(),q.others(),5)));
        var modern=doc(q);modern.putInt("DataVersion",3955);
        pass("strict legacy DataVersion cannot be interpreted as modern Fabric/NeoForge",refused(modern));
        var foreign=doc(q);foreign.put("NeoForgeData",new CompoundTag());
        pass("foreign platform persistent marker fails closed",refused(foreign));
        var wrong=doc(q);wrong.putUUID("UUID",new UUID(12,6));
        pass("wrong native player UUID cannot read another fixture authority",refused(wrong));
        var n=doc(q);n.getList("Inventory",Tag.TAG_COMPOUND).getCompound(0).putInt("Count",2);
        pass("stock legacy BYTE Count is mandatory despite numerically same INTEGER",refused(n));
        n=doc(q);n.getList("Inventory",Tag.TAG_COMPOUND).getCompound(0).putString("id","minecraft:player_head");
        pass("non-allowlisted native items and possible custom item types are rejected before codec",refused(n));
        n=doc(q);n.getList("Inventory",Tag.TAG_COMPOUND).getCompound(0).put("ForgeCaps",new CompoundTag());
        pass("hidden per-item Forge capability cannot masquerade as plain debit",refused(n));
        n=doc(q);n.getList("Inventory",Tag.TAG_COMPOUND).getCompound(0).putByte("Count",(byte)3);
        pass("otherwise valid gold with one unspent required iron is not exact custody",!binds(new Pair(parse(bytes(n)),baseline),q));
        n=doc(q);n.getList("Inventory",Tag.TAG_COMPOUND).getCompound(2).putByte("Count",(byte)2);
        pass("different untouched native stack does not match original approval",!binds(new Pair(parse(bytes(n)),baseline),q));
        n=doc(q);n.getCompound("ForgeCaps").putInt("PreservedFixture",10);
        pass("mutated unrelated root Forge capability is detected in exact custody",!binds(new Pair(parse(bytes(n)),baseline),q));
        n=doc(q);n.putInt("SelectedItemSlot",1);
        pass("selected hotbar slot drift is detected",!binds(new Pair(parse(bytes(n)),baseline),q));
        n=doc(q);n.getCompound(DATA_CARRIER).getCompound(LINE).putString("mode","FREE_VIRTUAL");
        pass("unrelated opening mode cannot be accepted as exact paid stock evidence",refused(n));
        var crc=after.clone();crc[crc.length-8]^=1;
        boolean bad=false;try{parse(crc);}catch(IOException expected){bad=true;}
        pass("trailer CRC corruption is refused without player loader fallback",bad);
        var suffix=Arrays.copyOf(after,after.length+1);
        bad=false;try{parse(suffix);}catch(IOException expected){bad=true;}
        pass("a suffix or concatenated GZIP member does not qualify",bad);
        var b=nativePath(root,".dat_old");var p=nativePath(root,".dat");
        setPair(root,after,before);
        pass("read-only two-file observer matches distinct exact primary and stock-format predecessor",
            pair(root).isPresent()&&observed(pair(root).orElseThrow(),q).backup().equals(q.base()));
        Files.delete(p);
        pass("missing primary cannot fall back to valid detached predecessor",pair(root).isEmpty());
        Files.createSymbolicLink(p,b);
        pass("symlink primary cannot convert predecessor into current authority",pair(root).isEmpty());
        Files.delete(p);Files.createLink(p,b);
        pass("shared inode/hard-linked paths never qualify",pair(root).isEmpty());
        Files.delete(p);
        pass("noncanonical directory traversal cannot become valid read path",pair(root.resolve("missing/..")).isEmpty());
    }
    public static void main(String[] args)throws Exception{init();mainProof(Path.of(args[0]));}
}
