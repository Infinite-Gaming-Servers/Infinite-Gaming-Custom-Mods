package dev.igs.crates.preview;

import dev.igs.recovery.HeldStockReader.Observed;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;

/** A detached forecast from bounded compressed stock NBT, never a player inventory or a stack to deliver. */
public final class NativeStockProjection {
    private NativeStockProjection(){}
    public enum Price {ONE_VIRTUAL_KEY,ITEM_COST,ISSUED_KEY}
    public enum State {MATCH_HELD_UNSETTLED,NO_CURRENT_AUTHORITY,PRICE_MISMATCH,SOURCE_CHANGED,SCOPE_MISMATCH,STOCK_CHANGED,OCCUPIED,REWARD_MISMATCH}
    public record Outcome(State state,String forecast,String item,int count){}
    private static Outcome no(State s){return new Outcome(s,"","",0);}
    private static String sha(byte[] data){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));}catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}}
    static String digest(Map<Integer,CompoundTag> map,int except,int... more){
        try{var bytes=new ByteArrayOutputStream();try(var out=new DataOutputStream(bytes)){for(var row:new TreeMap<>(map).entrySet()){
            if(row.getKey()==except||(more.length==1&&row.getKey()==more[0]))continue;var b=row.getValue().toString().getBytes(StandardCharsets.UTF_8);out.writeInt(row.getKey());out.writeInt(b.length);out.write(b);
        }}return sha(bytes.toByteArray());}catch(IOException ex){throw new IllegalStateException(ex);}
    }
    public static final class Image{
        private final UUID owner;private final String primary;private final Set<String> entityTags;private final Map<Integer,CompoundTag> rows;
        private Image(UUID o,String p,Map<Integer,CompoundTag> r,Set<String> tags){owner=o;primary=p;rows=Map.copyOf(r);entityTags=Set.copyOf(tags);}
        public Set<String> entityTags(){return entityTags;}
        Map<Integer,CompoundTag> detachedRows(){var copy=new TreeMap<Integer,CompoundTag>();rows.forEach((i,t)->copy.put(i,t.copy()));return copy;}
        public String companions(int debit,int award){return digest(rows,debit,award);}
        public UUID owner(){return owner;}public String primary(){return primary;}public String companions(int slot){return digest(rows,slot);}
        public String inventory(){return digest(rows,-1);}public boolean occupied(int slot){return rows.containsKey(slot);}
    }
    /** Does not read a file or client packet. The caller supplies bytes from its own isolated fixture. */
    static int version(){return net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion();}
    private static long little(byte[] b,int p){return (b[p]&255L)|((b[p+1]&255L)<<8)|((b[p+2]&255L)<<16)|((b[p+3]&255L)<<24);}
    public static Image capture(byte[] compressed,StockWire wire)throws IOException{
        final int limit=1048576;
        if(wire==null||compressed==null||compressed.length<19||compressed.length>limit)throw new IOException("Unqualified stock size");
        byte[] source=compressed.clone(),plain;
        if(source[0]!=31||source[1]!=(byte)139||source[2]!=8||source[3]!=0)throw new IOException("Non-stock gzip member");
        var inflater=new Inflater(true);var output=new ByteArrayOutputStream();var crc=new CRC32();
        try{inflater.setInput(source,10,source.length-10);var chunk=new byte[8192];
            while(!inflater.finished()){int n=inflater.inflate(chunk);if((n<=0&&!inflater.finished())||n>limit-output.size())throw new IOException("Unqualified inflated bytes");output.write(chunk,0,n);crc.update(chunk,0,n);}
            if(inflater.getRemaining()!=8||little(source,source.length-8)!=crc.getValue()||little(source,source.length-4)!=output.size())throw new IOException("Invalid stock member trailer");plain=output.toByteArray();
        }catch(DataFormatException invalid){throw new IOException("Invalid compressed stock member",invalid);}finally{inflater.end();}
        try(var in=new DataInputStream(new ByteArrayInputStream(plain))){
            var root=NbtIo.read(in,StockWire.budget());
            if(in.read()!=-1||!root.contains("DataVersion",Tag.TAG_INT)||root.getInt("DataVersion")!=version()||!root.hasUUID("UUID")||!root.contains("Inventory",Tag.TAG_LIST))throw new IOException("Unqualified stock root");
            var list=(ListTag)root.get("Inventory");
            if(list==null||list.size()>41||(!list.isEmpty()&&list.getElementType()!=Tag.TAG_COMPOUND))throw new IOException("Unqualified inventory");
            var rows=new TreeMap<Integer,CompoundTag>();
            for(int n=0;n<list.size();n++){
                var i=list.getCompound(n);
                if(!i.contains("Slot",Tag.TAG_BYTE)||!i.contains("id",Tag.TAG_STRING)||!wire.canonical(i))throw new IOException("Invalid native slot record");
                int s=Byte.toUnsignedInt(i.getByte("Slot"));
                if(!(s<=35||(s>=100&&s<=103)||s==150)||rows.put(s,i.copy())!=null)throw new IOException("Invalid or duplicate slot");
            }
            var labels=new HashSet<String>();if(root.contains("Tags")){
                if(!root.contains("Tags",Tag.TAG_LIST))throw new IOException("Unqualified entity tag list");
                var tags=(ListTag)root.get("Tags");
                if(tags==null||tags.size()>1024||(!tags.isEmpty()&&tags.getElementType()!=Tag.TAG_STRING))throw new IOException("Unqualified entity tags");
                for(int i=0;i<tags.size();i++){var tag=tags.getString(i);if(!labels.add(tag))throw new IOException("Duplicate entity tag");}
            }
            return new Image(root.getUUID("UUID"),sha(source),rows,labels);
        }
    }
    public static Outcome inspect(Observed h,ConfiguredOffer.Basis current,Price price,UUID owner,UUID attempt,UUID lease,String realm,String epoch,int slot,Image image,String choice,ItemStack stack,StockWire wire){
        if(h==null||!h.reviewedAtRead())return no(State.NO_CURRENT_AUTHORITY);
        if(price!=Price.ONE_VIRTUAL_KEY||current==null||!"normal".equals(current.key()))return no(State.PRICE_MISMATCH);
        var t=h.terms();if(!"gold".equals(current.crate())||!t.offer().equals(current.digest()))return no(State.SOURCE_CHANGED);
        var r=h.request();if(!r.owner().equals(owner)||!r.attempt().equals(attempt)||!r.lease().equals(lease)||!h.realm().equals(realm)||!h.epoch().equals(epoch)||r.awardSlot()!=slot||image==null||!image.owner.equals(owner))return no(State.SCOPE_MISMATCH);
        if(!r.primary().equals(image.primary())||!r.otherSlots().equals(image.companions(slot)))return no(State.STOCK_CHANGED);
        if(image.occupied(slot))return no(State.OCCUPIED);
        var opt=current.options().stream().filter(o->o.id().equals(t.reward())).findFirst();
        if(wire==null||stack==null||stack.isEmpty()||!t.reward().equals(choice)||opt.isEmpty()||!opt.get().rarity().equals(t.rarity())||!opt.get().item().equals(t.item())||opt.get().quantity()!=t.quantity()||t.cap()!=current.cap()||t.period()!=current.period())return no(State.REWARD_MISMATCH);
        CompoundTag n=wire.encode(stack),want=wire.plain(t.item(),t.quantity());
        if(want==null||!want.equals(n))return no(State.REWARD_MISMATCH);
        var copy=n.copy();copy.putByte("Slot",(byte)slot);var projected=new TreeMap<>(image.rows);projected.put(slot,copy);
        return new Outcome(State.MATCH_HELD_UNSETTLED,digest(projected,-1),t.item(),t.quantity());
    }
}
